package com.labasset.common;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 时间输出口径（S15 起）：库里存 UTC 的 DATETIME，对外一律 ISO8601 带 Z。
 *
 * <p>直接 {@code LocalDateTime.toString()} 会得到 {@code 2026-11-21T14:36:30} 这样没有时区的串，
 * 前端 new Date(...) 会按本地时区解释，比真实时刻差 8 小时。这里统一补成 {@code ...Z}。
 */
public final class Times {

    private Times() {
    }

    public static String utc(LocalDateTime value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC).toString();
    }
}
