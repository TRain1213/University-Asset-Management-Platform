package com.labasset.common;

/**
 * 业务失败：携带契约里的错误码与对外消息。
 * 由 GlobalExceptionHandler 统一折算成 ErrorEnvelope，不把内部细节写给客户端。
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode code;

    public BusinessException(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
