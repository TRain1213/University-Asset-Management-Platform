package com.labasset.apply;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 设备申请单投影（契约 `DeviceApply`，S21）。
 *
 * <p>三个状态分层给前端：`reviewStatus` 是持久化的审核状态（PENDING/APPROVED/REJECTED）；
 * `executionStatus` 与 `progress` 都是派生值，不另立第二套持久化列。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record DeviceApplyView(String id,
                              String applyNo,
                              String labId,
                              String labNameSnapshot,
                              PersonView applicant,
                              String purpose,
                              String expectedReturnAt,
                              String reviewStatus,
                              String executionStatus,
                              String progress,
                              int itemCount,
                              int returnedCount,
                              List<DeviceApplyItemView> items,
                              AuditView audit,
                              String submittedAt,
                              String lentAt) {
}
