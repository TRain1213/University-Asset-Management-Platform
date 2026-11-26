package com.labasset.idempotency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.util.Set;

/**
 * 写请求的请求体与响应体缓存，给幂等拦截器取指纹、存回放体。
 *
 * 缓存失败（请求体过大）按 400 交给统一封套处理，不静默放行。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class CachedBodyFilter extends OncePerRequestFilter {

    public static final String REQUEST_ATTRIBUTE = "labasset.cachedRequest";
    public static final String RESPONSE_ATTRIBUTE = "labasset.cachedResponse";

    private static final Set<String> CACHED_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!request.getRequestURI().startsWith("/api/v1/") || !CACHED_METHODS.contains(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        CachedBodyHttpServletRequest cachedRequest;
        try {
            cachedRequest = new CachedBodyHttpServletRequest(request);
        } catch (IllegalArgumentException tooLarge) {
            response.setStatus(400);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"id\":\"bad-request\",\"code\":\"BAD_REQUEST\",\"requestId\":\"unknown\","
                    + "\"data\":{\"message\":\"请求体过大\"}}");
            return;
        }
        ContentCachingResponseWrapper cachedResponse = new ContentCachingResponseWrapper(response);
        request.setAttribute(REQUEST_ATTRIBUTE, cachedRequest);
        request.setAttribute(RESPONSE_ATTRIBUTE, cachedResponse);
        try {
            chain.doFilter(cachedRequest, cachedResponse);
        } finally {
            cachedResponse.copyBodyToResponse();
        }
    }
}
