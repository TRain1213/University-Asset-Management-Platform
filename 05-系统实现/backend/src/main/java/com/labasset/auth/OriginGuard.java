package com.labasset.auth;

import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 同源校验：认证类写请求要求 Origin 命中白名单；没有 Origin 时退而要求同源 Referer。
 * 缺失来源直接 403（契约：缺失来源失败），不做「没有来源就当同源」的放行。
 */
@Component
public class OriginGuard {

    private final List<String> allowedOrigins;

    public OriginGuard(@Value("${labasset.security.allowed-origins:}") String configured) {
        List<String> origins = new ArrayList<>();
        for (String item : StringUtils.commaDelimitedListToStringArray(configured)) {
            if (StringUtils.hasText(item)) {
                origins.add(item.trim().toLowerCase(Locale.ROOT));
            }
        }
        origins.add("http://127.0.0.1:5241");
        origins.add("http://localhost:5241");
        origins.add("http://127.0.0.1:4173");
        origins.add("http://localhost:4173");
        origins.add("http://127.0.0.1:8080");
        origins.add("http://localhost:8080");
        this.allowedOrigins = List.copyOf(origins);
    }

    public void requireSameOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        if (StringUtils.hasText(origin)) {
            if (matches(origin)) {
                return;
            }
            throw new BusinessException(ErrorCode.ORIGIN_REJECTED, "来源校验未通过");
        }
        String referer = request.getHeader("Referer");
        if (StringUtils.hasText(referer)) {
            try {
                URI uri = URI.create(referer);
                String base = uri.getPort() > 0
                        ? uri.getScheme() + "://" + uri.getHost() + ":" + uri.getPort()
                        : uri.getScheme() + "://" + uri.getHost();
                if (matches(base)) {
                    return;
                }
            } catch (IllegalArgumentException ignored) {
                // 落到下面统一拒绝
            }
        }
        throw new BusinessException(ErrorCode.ORIGIN_REJECTED, "缺少或非法的来源信息");
    }

    private boolean matches(String origin) {
        return allowedOrigins.contains(origin.trim().toLowerCase(Locale.ROOT));
    }
}
