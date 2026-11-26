package com.labasset.common;

/** 422 的字段级原因；reason 取值与 OpenAPI ErrorField.reason 枚举一致。 */
public record ErrorField(String field, String reason) {

    public static final String REQUIRED = "REQUIRED";
    public static final String TYPE = "TYPE";
    public static final String FORMAT = "FORMAT";
    public static final String RANGE = "RANGE";
    public static final String UNKNOWN_FIELD = "UNKNOWN_FIELD";
    public static final String INVALID_COMBINATION = "INVALID_COMBINATION";
}