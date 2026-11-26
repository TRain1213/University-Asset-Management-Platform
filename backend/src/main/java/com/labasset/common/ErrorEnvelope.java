package com.labasset.common;

/**
 * 失败统一响应体，对应 OpenAPI ErrorEnvelope：{id, code, requestId, data}。
 * id 与 requestId 都是 1—64 位字符串；S01 骨架期错误响应的 id 先取本次 requestId，
 * 等 G1 接入幂等键后再按契约区分（幂等重放须保留原 id）。
 */
public record ErrorEnvelope(String id, String code, String requestId, ErrorData data) {

    public static ErrorEnvelope of(ErrorCode code, String requestId, ErrorData data) {
        return new ErrorEnvelope(requestId, code.name(), requestId, data);
    }
}