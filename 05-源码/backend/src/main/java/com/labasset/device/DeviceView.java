package com.labasset.device;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.common.Times;

/**
 * 设备对外投影（契约 `Device`，S18）。
 *
 * <p>{@code @JsonInclude(ALWAYS)}：全局是 non_null，会把 storageLocation/remark/serialNo/acquiredAt 这些
 * 「允许为空」的键整块吞掉；契约里它们是 nullable 而不是可以缺，前端还要靠 null 显示「未维护」。
 *
 * <p>三个状态字段都是推导值，不是库字段：{@code borrowState} 看未结束借用与 PENDING 归还单，
 * {@code repairRestricted} 看未闭合报修与 restrict_flag，{@code displayStatus} 是这两件事的组合，{@code canBorrow}
 * 另外要求实验室/类别/型号都处于启用。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record DeviceView(String id,
                         String assetNo,
                         String name,
                         String labId,
                         String labName,
                         String deviceCategoryId,
                         String categoryName,
                         String deviceModelId,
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

    public static DeviceView of(DeviceRow row) {
        return new DeviceView(
                String.valueOf(row.getId()),
                row.getAssetNo(),
                row.getName(),
                String.valueOf(row.getLabId()),
                row.getLabName(),
                row.getDeviceCategoryId() == null ? null : String.valueOf(row.getDeviceCategoryId()),
                row.getCategoryName(),
                String.valueOf(row.getDeviceModelId()),
                row.getModelName(),
                row.getLocation(),
                row.getRemark(),
                Times.utc(row.getCreatedAt()),
                Times.utc(row.getUpdatedAt()),
                row.getBorrowState(),
                row.getRepairRestricted() != null && row.getRepairRestricted() == 1,
                row.getCanBorrow() != null && row.getCanBorrow() == 1,
                row.getDisplayStatus(),
                Times.utc(row.getAcquiredAt()),
                row.getSerialNo());
    }
}
