package com.labasset.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;

/**
 * 统一成功响应（S16 起新控制器用这个，不再各自抄一遍 ok()）。
 *
 * <p>信封形状固定：{@code {id, code, requestId, data}}；{@code id} 是稳定业务结果标识
 * （通常是操作者或结果对象 ID），{@code requestId} 是本次 HTTP 追踪号。
 */
public final class ApiResponses {

    private ApiResponses() {
    }

    public static <T> ResponseEntity<ApiResponse<T>> ok(long resultId, T data, HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        String requestId = value == null ? "unknown" : value.toString();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(String.valueOf(resultId), requestId, data));
    }
}
