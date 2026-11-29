package com.labasset.common;

import java.util.regex.Pattern;

/**
 * 分页参数解析与校验工具，保留各接口原有错误码与提示文案。
 */
public final class Pages {

    private static final Pattern POSITIVE = Pattern.compile("^[1-9][0-9]*$");

    private Pages() {
    }

    /** 校验整型页码与页大小（page >= 1 且 1 <= size <= maxSize）。 */
    public static void requirePageAndSize(int page, int size, int maxSize) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须从 1 开始");
        }
        if (size < 1 || size > maxSize) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须在 1—" + maxSize + " 之间");
        }
    }

    /** 解析字符串页码，空返回 1，非法报「page 必须是正整数」。 */
    public static long parsePage(String raw) {
        if (raw == null || raw.isBlank()) {
            return 1;
        }
        try {
            long value = Long.parseLong(raw.trim());
            if (value < 1) {
                throw new NumberFormatException("non-positive");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须是正整数");
        }
    }

    /** 解析字符串页大小，空返回 defaultSize，上限 maxSize。 */
    public static int parseSize(String raw, int defaultSize, int maxSize) {
        if (raw == null || raw.isBlank()) {
            return defaultSize;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1) {
                throw new NumberFormatException("non-positive");
            }
            if (value > maxSize) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 上限为 " + maxSize);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须是正整数");
        }
    }

    /** 解析正整数查询/路径参数（支持 fallback，且上限 Integer.MAX_VALUE）。 */
    public static long parsePositive(String raw, String field, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String value = raw.trim();
        if (!POSITIVE.matcher(value).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是正整数");
        }
        long parsed = Long.parseLong(value);
        if (parsed > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 超出范围");
        }
        return parsed;
    }

    /** 解析页大小参数（带上限校验，报「size 不能超过 N」）。 */
    public static long parseSizeWithLimit(String raw, long fallback, long maxSize) {
        long size = parsePositive(raw, "size", fallback);
        if (size > maxSize) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 不能超过 " + maxSize);
        }
        return size;
    }

    public static int clampPage(int page) {
        return Math.max(page, 1);
    }

    public static int clampSize(int size, int maxSize) {
        return Math.min(Math.max(size, 1), maxSize);
    }
}
