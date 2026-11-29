package com.labasset.device;

import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;

/**
 * 设备展示态（S18，契约 `Device.displayStatus`）。
 *
 * <p>六个桶互斥，全部由事实推导，不落库、不作为可写字段：
 * <ul>
 *   <li>借用侧：存在未结束借用（{@code asset_borrow.ended_at IS NULL}）→ BORROWED；其中又有 PENDING 归还单 → RETURN_PENDING。</li>
 *   <li>维修侧：存在未闭合报修单或 {@code restrict_flag = 1} → 带 _REPAIRING 后缀。</li>
 * </ul>
 * 「无借用且无维修限制」只是可借的必要条件，实验室/类别/型号任一停用都会让 {@code canBorrow=false}，
 * 但不会新增第七个桶。
 */
public enum DeviceDisplayStatus {
    AVAILABLE,
    REPAIRING,
    BORROWED,
    BORROWED_REPAIRING,
    RETURN_PENDING,
    RETURN_PENDING_REPAIRING;

    /** 查询参数解析：空值放过，非法值 422（契约里 displayStatus 是枚举，不是自由文本）。 */
    public static String parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        for (DeviceDisplayStatus status : values()) {
            if (status.name().equals(value)) {
                return value;
            }
        }
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "displayStatus 只能是 AVAILABLE/REPAIRING/BORROWED/BORROWED_REPAIRING/RETURN_PENDING/RETURN_PENDING_REPAIRING");
    }
}
