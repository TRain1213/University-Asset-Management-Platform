package com.labasset.ledger;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 台账条目对外投影（S37，契约 E22）。
 *
 * <p>目标资产按 assetType 只回一侧，另一侧为 null；`keeper`、`remark` 可空且必须显式输出（前端要区分
 * 「没指定责任人」与「字段缺失」）。`updatedAt` 取 `maintained_at`，即最近一次台账维护时刻，
 * 不是主数据的 updated_at。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record LedgerEntryView(
        long id,
        String assetType,
        Long deviceId,
        Long consumableId,
        long labId,
        KeeperView keeper,
        String remark,
        DevicePart device,
        ConsumablePart consumable,
        String updatedAt) {

    /** 责任人：当前显示名引用，不是历史姓名快照（契约明写）。 */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record KeeperView(long userId, String name) {
    }

    /** 设备侧只读引用：位置与四状态字段都从设备主数据与业务事实现算。 */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record DevicePart(
            long id,
            String assetNo,
            String name,
            long labId,
            String labName,
            long deviceCategoryId,
            String categoryName,
            long deviceModelId,
            String modelName,
            String storageLocation,
            String remark,
            String createdAt,
            String updatedAt,
            String borrowState,
            boolean repairRestricted,
            boolean canBorrow,
            String displayStatus,
            String acquiredAt,
            String serialNo) {
    }

    /** 耗材侧只读引用：库存是唯一权威数量，台账不存第二套余额。 */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record ConsumablePart(
            long id,
            String code,
            String name,
            String specification,
            String unit,
            long labId,
            String labName,
            long consumableCategoryId,
            String categoryName,
            long stock,
            long warningThreshold,
            String warningState,
            String remark,
            String createdAt,
            String updatedAt,
            String status) {
    }

    public static LedgerEntryPageView page(List<LedgerEntryView> items, long page, long size, long total) {
        return new LedgerEntryPageView(items, page, size, total, total == 0 ? 0 : (total + size - 1) / size);
    }
}