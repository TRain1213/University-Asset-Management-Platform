package com.labasset.common;

/**
 * 统一错误码。取值与 OpenAPI components.schemas.ErrorEnvelope.code 的 25 个枚举一一对应，
 * HTTP 状态取自 api-index.json 的 errorCodesByHttp（每个码在现行契约里只有一个状态）。
 */
public enum ErrorCode {

    BAD_REQUEST(400),
    UNAUTHENTICATED(401),
    INVALID_CREDENTIALS(401),
    FORBIDDEN(403),
    CSRF_REJECTED(403),
    ORIGIN_REJECTED(403),
    NOT_FOUND(404),
    VALIDATION_FAILED(422),
    DUPLICATE_IDENTIFIER(409),
    REFERENCE_EXISTS(409),
    LAST_SYSTEM_ADMIN(409),
    INVALID_REFERENCE(409),
    STATE_CONFLICT(409),
    DEVICE_UNAVAILABLE(409),
    OPEN_REPORT_EXISTS(409),
    UNREPAIRED_LOCKED(409),
    INSUFFICIENT_STOCK(409),
    UNIT_HISTORY_LOCKED(409),
    IMMUTABLE_HISTORY(409),
    IDEMPOTENCY_CONFLICT(409),
    REGISTRATION_REJECTED(409),
    CREDENTIAL_CHECK_FAILED(409),
    QUANTITY_OVERFLOW(409),
    INTERNAL_ERROR(500),
    SERVICE_UNAVAILABLE(503);

    private final int httpStatus;

    ErrorCode(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }
}