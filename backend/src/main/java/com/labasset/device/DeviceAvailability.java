package com.labasset.device;

/**
 * 设备可用性与展示态的**唯一一处**规则（S20）。
 *
 * <p>与 {@code DeviceMapper.DERIVED} 里的 CASE 表达式逐条对应，改这里就必须同步那段 SQL，
 * 并由 {@code S20DeviceStatusLocalCheck} 的矩阵用例盯着两边是否还一致。
 *
 * <ul>
 *   <li>借用侧：有未结束借用（{@code ended_at IS NULL}）即 BORROWED；其中挂 PENDING 归还单即 RETURN_PENDING。</li>
 *   <li>维修侧：有未闭合报修单（{@code status != 'COMPLETED'}）或 {@code restrict_flag = 1} 即受限，取或。</li>
 *   <li>可借：无有效借用 ∧ 无维修限制 ∧ 实验室/型号/类别都启用。停用只影响可借，不新增展示态。</li>
 * </ul>
 */
public record DeviceAvailability(int activeBorrows,
                                 int pendingReturns,
                                 int openReports,
                                 int restrictFlag,
                                 boolean labEnabled,
                                 boolean modelEnabled,
                                 boolean categoryEnabled) {

    public static DeviceAvailability of(DeviceFacts facts) {
        if (facts == null) {
            throw new IllegalArgumentException("facts 为空");
        }
        return new DeviceAvailability(
                value(facts.getActiveBorrows()),
                value(facts.getPendingReturns()),
                value(facts.getOpenReports()),
                value(facts.getRestrictFlag()),
                value(facts.getLabEnabled()) == 1,
                value(facts.getModelEnabled()) == 1,
                value(facts.getCategoryEnabled()) == 1);
    }

    /** 借用侧三态，给列表与前端用的粗粒度标签。 */
    public String borrowState() {
        if (pendingReturns > 0) {
            return "RETURN_PENDING";
        }
        return activeBorrows > 0 ? "BORROWED" : "NONE";
    }

    public boolean repairRestricted() {
        return openReports > 0 || restrictFlag == 1;
    }

    /** 六个桶互斥；顺序就是优先级：待归还 > 借用中 > 维修中 > 可借。 */
    public String displayStatus() {
        boolean borrowed = activeBorrows > 0;
        boolean returning = pendingReturns > 0;
        boolean restricted = repairRestricted();
        if (returning && restricted) {
            return "RETURN_PENDING_REPAIRING";
        }
        if (returning) {
            return "RETURN_PENDING";
        }
        if (borrowed && restricted) {
            return "BORROWED_REPAIRING";
        }
        if (borrowed) {
            return "BORROWED";
        }
        return restricted ? "REPAIRING" : "AVAILABLE";
    }

    public boolean canBorrow() {
        return activeBorrows == 0 && openReports == 0 && restrictFlag == 0
                && labEnabled && modelEnabled && categoryEnabled;
    }

    private static int value(Integer raw) {
        return raw == null ? 0 : raw;
    }
}
