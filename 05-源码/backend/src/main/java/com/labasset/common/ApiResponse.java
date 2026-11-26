package com.labasset.common;

/**
 * 成功统一响应体，对应 OpenAPI 各 xxxResponse：{id, code:"OK", requestId, data}。
 * id 是稳定业务结果标识（GET 类用它标识被读取的业务结果），requestId 是本次 HTTP 追踪号。
 */
public record ApiResponse<T>(String id, String code, String requestId, T data) {

    public static final String OK = "OK";

    public static <T> ApiResponse<T> ok(String id, String requestId, T data) {
        return new ApiResponse<>(id, OK, requestId, data);
    }
}