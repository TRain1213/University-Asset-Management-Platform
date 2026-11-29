package com.labasset.common;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 错误数据体。只放通用消息与（仅 422）字段原因；
 * 不放入对象存在性、归属、库存、SQL、堆栈或任何字典/配置信息。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorData(String message, List<ErrorField> fields, Long availableQuantity) {

    public static ErrorData of(String message) {
        return new ErrorData(message, null, null);
    }

    public static ErrorData of(String message, List<ErrorField> fields) {
        return new ErrorData(message, fields, null);
    }
}