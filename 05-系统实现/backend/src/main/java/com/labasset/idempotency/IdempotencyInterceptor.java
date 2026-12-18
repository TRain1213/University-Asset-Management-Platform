package com.labasset.idempotency;

import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/**
 * 幂等拦截（S13）：在鉴权之后执行，因此拿得到当前用户。
 *
 * 行为：
 * - 清单里的写接口必须带 `Idempotency-Key`（8—128 位可打印 ASCII），缺了 400，不静默放行；
 * - 同键同指纹且已成功 → 直接回放首次的状态码与响应体，并加 `Idempotent-Replay: true`；
 * - 同键不同指纹 → 409 IDEMPOTENCY_CONFLICT；
 * - 同键仍在处理中 → 409 STATE_CONFLICT，不自动重放；
 * - 业务失败（非 2xx）→ 释放占位，同一个键可以重试；
 * - 记录过期（24 小时）→ 同键按新请求重新占用。
 */
@Component
public class IdempotencyInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyInterceptor.class);
    private static final String CLAIM_ATTRIBUTE = "labasset.idempotencyClaim";
    public static final String HEADER = "Idempotency-Key";

    private final IdempotencyRouteRegistry registry;
    private final IdempotencyService service;

    public IdempotencyInterceptor(IdempotencyRouteRegistry registry, IdempotencyService service) {
        this.registry = registry;
        this.service = service;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!isMutating(request.getMethod())) {
            return true;
        }
        var route = registry.match(request.getMethod(), request.getRequestURI());
        if (route.isEmpty()) {
            return true;
        }
        String key = request.getHeader(HEADER);
        if (key == null || key.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该接口需要 Idempotency-Key 请求头");
        }
        if (!service.isKeyWellFormed(key)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "Idempotency-Key 需为 8—128 位可打印字符");
        }
        SessionContext context = AuthContext.require(request);
        String fingerprint = fingerprint(request.getMethod(), request.getRequestURI(), body(request));
        IdempotencyService.Decision decision = service.claim(
                context.user().getId(), route.get().path(), key, fingerprint);
        switch (decision.kind()) {
            case PROCEED -> {
                request.setAttribute(CLAIM_ATTRIBUTE, decision.rowId());
                return true;
            }
            case REPLAY -> {
                writeReplay(response, decision);
                log.info("幂等回放 userId={} route={} status={}", context.user().getId(), route.get().path(), decision.status());
                return false;
            }
            case CONFLICT -> throw new BusinessException(ErrorCode.IDEMPOTENCY_CONFLICT, decision.message());
            case IN_PROGRESS -> throw new BusinessException(ErrorCode.STATE_CONFLICT, decision.message());
            default -> throw new BusinessException(ErrorCode.INTERNAL_ERROR, "幂等处理异常");
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        Object claim = request.getAttribute(CLAIM_ATTRIBUTE);
        if (!(claim instanceof Long rowId) || rowId < 0) {
            return;
        }
        int status = response.getStatus();
        if (status >= 200 && status < 300) {
            service.succeed(rowId, status, responseBody(request));
        } else {
            service.release(rowId);
        }
    }

    private void writeReplay(HttpServletResponse response, IdempotencyService.Decision decision) {
        response.setStatus(decision.status() == null ? 200 : decision.status());
        response.setContentType("application/json;charset=UTF-8");
        // 契约里写作 Idempotent-Replayed；旧名保留一版，方便脚本过渡
        response.setHeader("Idempotent-Replayed", "true");
        response.setHeader("Idempotent-Replay", "true");
        response.setHeader("Cache-Control", "no-store");
        if (decision.body() != null) {
            try {
                response.getWriter().write(decision.body());
                response.getWriter().flush();
            } catch (java.io.IOException e) {
                throw new BusinessException(ErrorCode.INTERNAL_ERROR, "回放响应写入失败");
            }
        }
    }

    private String responseBody(HttpServletRequest request) {
        Object wrapper = request.getAttribute(CachedBodyFilter.RESPONSE_ATTRIBUTE);
        if (wrapper instanceof ContentCachingResponseWrapper cached) {
            return new String(cached.getContentAsByteArray(), StandardCharsets.UTF_8);
        }
        return null;
    }

    private String body(HttpServletRequest request) {
        Object cached = request.getAttribute(CachedBodyFilter.REQUEST_ATTRIBUTE);
        if (cached instanceof CachedBodyHttpServletRequest wrapper) {
            return new String(wrapper.getCachedBody(), StandardCharsets.UTF_8);
        }
        return "";
    }

    /** 指纹 = SHA-256(方法 + 空格 + 实际请求路径 + 换行 + 原始请求体)，不掺入用户与时间。 */
    private String fingerprint(String method, String routePath, String body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] raw = digest.digest((method + " " + routePath + "\n" + body).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private boolean isMutating(String method) {
        return !(HttpMethod.GET.matches(method) || HttpMethod.HEAD.matches(method) || HttpMethod.OPTIONS.matches(method));
    }
}
