package com.labasset.repair;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;

/**
 * 报修单投影（契约 `RepairReport`，S29 只出登记阶段的字段）。
 *
 * <p>`processRemark`/`processingAt`/`completedAt`/`finalRecord` 在本步恒为 null 且**显式下发**：
 * 前端要能区分「还没处理」与「字段不存在」，所以整个视图用 ALWAYS。
 * 注意 DDL 的 `device_repair_report` 没有 processing 备注与处理时刻列，S30 处理这两项时
 * 要从同事务的留痕里取，不能伪造。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record RepairReportView(
        String id,
        String reportNo,
        String labId,
        ReportedDeviceSnapView device,
        PersonView reporter,
        String sourceReturnId,
        String faultDescription,
        String status,
        String processRemark,
        String reportedAt,
        String processingAt,
        String completedAt,
        RepairRecordView finalRecord) {
}