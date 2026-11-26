package com.labasset.auth;

import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/**
 * 逐接口鉴权（S11）：先按「方法 + 路径」查固定规则，再验会话、角色与 CSRF。
 *
 * 顺序固定为：规则 → 同源（写请求）→ 会话 → 角色 → CSRF。
 * 查不到规则一律拒绝（默认拒绝），不因为「忘了配」而放行。
 * 角色级判断只看接口自身的允许角色；对象与实验室范围由各接口用 AccessScope 自己收窄。
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(AuthInterceptor.class);

    private final SessionService sessionService;
    private final OriginGuard originGuard;
    private final PermissionRegistry permissionRegistry;

    public AuthInterceptor(SessionService sessionService,
                           OriginGuard originGuard,
                           PermissionRegistry permissionRegistry) {
        this.sessionService = sessionService;
        this.originGuard = originGuard;
        this.permissionRegistry = permissionRegistry;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        boolean mutating = isMutating(method);

        Optional<PermissionRegistry.Rule> matched = permissionRegistry.match(method, path);
        if (matched.isEmpty()) {
            log.info("鉴权默认拒绝 method={} path={}", method, path);
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该接口");
        }
        PermissionRegistry.Rule rule = matched.get();

        if (mutating) {
            originGuard.requireSameOrigin(request);
        }
        if (rule.isPublic()) {
            return true;
        }

        SessionContext context = sessionService.require(readSessionCookie(request));
        request.setAttribute(AuthCookies.CONTEXT_ATTRIBUTE, context);

        String role = context.user().getRole() == null ? "" : context.user().getRole().name();
        if (!rule.allows(role)) {
            log.info("鉴权角色不足 userId={} role={} method={} path={}", context.user().getId(), role, method, path);
            throw new BusinessException(ErrorCode.FORBIDDEN, "无权访问该接口");
        }

        if (mutating) {
            String header = request.getHeader(AuthCookies.CSRF_HEADER);
            if (header == null || header.isEmpty()
                    || !SessionTokens.same(SessionTokens.sha256(header), context.session().getCsrfTokenHash())) {
                throw new BusinessException(ErrorCode.CSRF_REJECTED, "CSRF 校验未通过");
            }
        }
        return true;
    }

    private boolean isMutating(String method) {
        return !(HttpMethod.GET.matches(method) || HttpMethod.HEAD.matches(method) || HttpMethod.OPTIONS.matches(method));
    }

    private String readSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (AuthCookies.SESSION.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
