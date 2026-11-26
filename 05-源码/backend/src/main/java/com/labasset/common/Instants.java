package com.labasset.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * 时间输入口径（S21 起公用）：契约要求「ISO8601 带时区，输入必须有 Z 或 ±HH:mm，输出规范为 UTC Z」。
 *
 * <p>只接受两类输入：`yyyy-MM-dd`（按当日零点算）与带时区的完整时刻；裸的 `LocalDateTime`
 * 一律拒绝——没有时区的时刻在服务端怎么解释都可能错 8 小时，宁可让调用方补齐。
 */
public final class Instants {

    private Instants() {
    }

    public static LocalDateTime parseUtc(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必填");
        }
        String value = raw.trim();
        try {
            if (value.length() == 10 && value.charAt(4) == '-' && value.charAt(7) == '-') {
                return LocalDate.parse(value).atStartOfDay();
            }
            return OffsetDateTime.parse(value).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    field + " 必须是带时区的 ISO8601 时间（Z 或 ±HH:mm）");
        }
    }
}
