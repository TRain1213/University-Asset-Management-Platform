package com.labasset.common;

/**
 * ID 输入口径（R2-02 收敛）：路径参数与查询串里的 ID 都从这里解析。
 *
 * <p>这套校验原先在 13 个类里各写了一份，错误码与提示文案并不一致：业务日志查询用
 * {@link ErrorCode#BAD_REQUEST}，业务接口用 {@link ErrorCode#VALIDATION_FAILED}；
 * 「正整数ID」有的带空格、有的不带；有的先 trim 有的不 trim；日志过滤与型号/用户列表
 * 只拿它查库、不判正负。这里只把解析与校验的逻辑收到一处，<b>文案一字不改</b>——提示文案是接口行为
 * 的一部分，调用点按原先的行为挑对应方法，不要跨方法替换。
 */
public final class Ids {

    /** 十进制正整数：最长 19 位、不以 0 开头。先过格式再 parseLong，避免溢出走到异常分支。 */
    private static final String POSITIVE = "^[1-9][0-9]{0,18}$";

    private Ids() {
    }

    // ------------------------------------------------------------------ 正整数（VALIDATION_FAILED）

    /** 不 trim 的正整数 ID：{@code label + " 必须是正整数 ID"} / {@code label + " 超出范围"}。 */
    public static long requirePositiveId(String raw, String label) {
        return positive(raw, false, label + " 必须是正整数 ID", label + " 超出范围");
    }

    /** 先 trim 的正整数 ID，文案同 {@link #requirePositiveId}（申请单的查询串走这条）。 */
    public static long requireTrimmedPositiveId(String raw, String label) {
        return positive(raw, true, label + " 必须是正整数 ID", label + " 超出范围");
    }

    /** 两条提示由调用方给出的正整数 ID（发料单的文案不带「ID」后缀，只此一处）。 */
    public static long requirePositive(String raw, String invalidMessage, String overflowMessage) {
        return positive(raw, false, invalidMessage, overflowMessage);
    }

    /**
     * 可选的正整数 ID（空 → null）：{@code label + " 必须是正整数ID"} / {@code label + " 超出可表示范围"}。
     * 耗材与入库两处历史上「ID」前不留空格，保留原样。
     */
    public static Long optionalCompactPositiveId(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (!value.matches(POSITIVE)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, label + " 必须是正整数ID");
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, label + " 超出可表示范围");
        }
    }

    // ------------------------------------------------------------------ BIGINT 正整数（VALIDATION_FAILED）

    public static long requireCompactPositiveId(String raw, String label) {
        Long id = optionalCompactPositiveId(raw, label);
        if (id == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, label + " 必填");
        }
        return id;
    }

    /** 可选的 BIGINT 正整数 ID（空 → null）。 */
    public static Long optionalBigintId(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return requireBigintId(raw, label);
    }

    /** 必填的 BIGINT 正整数 ID：{@code label + " 必须是十进制正整数"} / {@code label + " 超出 BIGINT 范围"}。 */
    public static long requireBigintId(String raw, String label) {
        String value = raw == null ? "" : raw.trim();
        if (!value.matches(POSITIVE)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, label + " 必须是十进制正整数");
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, label + " 超出 BIGINT 范围");
        }
    }

    // ------------------------------------------------------------------ 正数 ID（VALIDATION_FAILED）

    /** 必填正数 ID：空、非数字、0 与负数都报 {@code label + " ID 必须是十进制正整数"}。 */
    public static long requireDigitId(String raw, String label) {
        String value = raw == null ? "" : raw.trim();
        return digit(value, label);
    }

    /** 同上但不 trim：归还单的请求体 ID 原先就不接受前后空格。 */
    public static long requireDigitIdNoTrim(String raw, String label) {
        return digit(raw, label);
    }

    // ------------------------------------------------------------------ 十进制数字（BAD_REQUEST）

    /**
     * 可选的正数 ID（空 → null，0 与负数按解析失败处理）：
     * 报 {@link ErrorCode#BAD_REQUEST}「ID 必须是十进制正整数」（业务日志的过滤参数走这条）。
     */
    public static Long optionalPositiveDigitId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long value = Long.parseLong(raw.trim());
            if (value <= 0) {
                throw new NumberFormatException("non-positive");
            }
            return value;
        } catch (NumberFormatException bad) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "ID 必须是十进制正整数");
        }
    }

    /**
     * 非空十进制正整数 ID：先判非空（{@code label + " ID 不能为空"}），再走 {@link #requireDigitId}。
     */
    public static long requireNonBlankDigitId(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, label + " ID 不能为空");
        }
        return requireDigitId(raw, label);
    }

    /** 可选非空十进制正整数 ID（空或空白 → null）。 */
    public static Long optionalNonBlankDigitId(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return requireNonBlankDigitId(raw, label);
    }

    /**
     * 可选十进制数字 ID（空 → null）：只判能不能解析，不判正负（型号与用户列表的过滤参数走这条）。
     * 解析失败是 {@link ErrorCode#BAD_REQUEST}「ID 必须是十进制数字」。
     */
    public static Long optionalDigitId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException bad) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "ID 必须是十进制数字");
        }
    }

    // ------------------------------------------------------------------ 内部

    private static long positive(String raw, boolean trim, String invalidMessage, String overflowMessage) {
        String value = trim && raw != null ? raw.trim() : raw;
        if (value == null || !value.matches(POSITIVE)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, invalidMessage);
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, overflowMessage);
        }
    }

    private static long digit(String value, String label) {
        try {
            long id = Long.parseLong(value);
            if (id <= 0) {
                throw new NumberFormatException("non-positive");
            }
            return id;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, label + " ID 必须是十进制正整数");
        }
    }
}