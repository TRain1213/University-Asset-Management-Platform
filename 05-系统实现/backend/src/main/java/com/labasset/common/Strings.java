package com.labasset.common;

/**
 * 字符串输入规整工具：去首尾空白并将空串折算为 {@code null}。
 */
public final class Strings {

    private Strings() {
    }

    public static String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
