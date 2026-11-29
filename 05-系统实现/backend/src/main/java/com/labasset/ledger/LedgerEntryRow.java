package com.labasset.ledger;

import java.time.LocalDateTime;

/**
 * 台账条目读模型（S37）：台账本体 + 目标资产（设备或耗材）的当前主数据 + 责任人显示名。
 *
 * <p>台账只存「指向哪种资产、责任人、台账备注、谁在什么时候维护过」，不存第二套库存、位置或状态；
 * 位置与在用状态一律由目标资产的主数据和业务事实现算（设备侧交给 {@code DeviceAvailability}）。
 */
public class LedgerEntryRow {

    private Long id;
    private Long assetDeviceId;
    private Long consumableId;
    private Long responsibleUserId;
    private String keeperName;
    private String remark;
    private LocalDateTime maintainedAt;
    private Long labId;
    private String labName;

    // 设备侧（asset_device + 型号 + 类别）
    private String assetNo;
    private String deviceName;
    private Long deviceModelId;
    private String modelName;
    private Long deviceCategoryId;
    private String deviceCategoryName;
    private String storageLocation;
    private String deviceRemark;
    private LocalDateTime deviceCreatedAt;
    private LocalDateTime deviceUpdatedAt;
    private LocalDateTime acquiredAt;
    private String serialNo;
    private Integer restrictFlag;
    private Integer labEnabled;
    private Integer modelEnabled;
    private Integer categoryEnabled;
    private Integer activeBorrows;
    private Integer pendingReturns;
    private Integer openReports;

    // 耗材侧（consumable + 类别）
    private String itemCode;
    private String consumableName;
    private String specification;
    private String unit;
    private Long consumableCategoryId;
    private String consumableCategoryName;
    private Long stock;
    private Long warningThreshold;
    private String consumableRemark;
    private LocalDateTime consumableCreatedAt;
    private LocalDateTime consumableUpdatedAt;
    private Integer consumableStatus;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getAssetDeviceId() { return assetDeviceId; }
    public void setAssetDeviceId(Long assetDeviceId) { this.assetDeviceId = assetDeviceId; }

    public Long getConsumableId() { return consumableId; }
    public void setConsumableId(Long consumableId) { this.consumableId = consumableId; }

    public Long getResponsibleUserId() { return responsibleUserId; }
    public void setResponsibleUserId(Long responsibleUserId) { this.responsibleUserId = responsibleUserId; }

    public String getKeeperName() { return keeperName; }
    public void setKeeperName(String keeperName) { this.keeperName = keeperName; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public LocalDateTime getMaintainedAt() { return maintainedAt; }
    public void setMaintainedAt(LocalDateTime maintainedAt) { this.maintainedAt = maintainedAt; }

    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }

    public String getLabName() { return labName; }
    public void setLabName(String labName) { this.labName = labName; }

    public String getAssetNo() { return assetNo; }
    public void setAssetNo(String assetNo) { this.assetNo = assetNo; }

    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }

    public Long getDeviceModelId() { return deviceModelId; }
    public void setDeviceModelId(Long deviceModelId) { this.deviceModelId = deviceModelId; }

    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }

    public Long getDeviceCategoryId() { return deviceCategoryId; }
    public void setDeviceCategoryId(Long deviceCategoryId) { this.deviceCategoryId = deviceCategoryId; }

    public String getDeviceCategoryName() { return deviceCategoryName; }
    public void setDeviceCategoryName(String deviceCategoryName) { this.deviceCategoryName = deviceCategoryName; }

    public String getStorageLocation() { return storageLocation; }
    public void setStorageLocation(String storageLocation) { this.storageLocation = storageLocation; }

    public String getDeviceRemark() { return deviceRemark; }
    public void setDeviceRemark(String deviceRemark) { this.deviceRemark = deviceRemark; }

    public LocalDateTime getDeviceCreatedAt() { return deviceCreatedAt; }
    public void setDeviceCreatedAt(LocalDateTime deviceCreatedAt) { this.deviceCreatedAt = deviceCreatedAt; }

    public LocalDateTime getDeviceUpdatedAt() { return deviceUpdatedAt; }
    public void setDeviceUpdatedAt(LocalDateTime deviceUpdatedAt) { this.deviceUpdatedAt = deviceUpdatedAt; }

    public LocalDateTime getAcquiredAt() { return acquiredAt; }
    public void setAcquiredAt(LocalDateTime acquiredAt) { this.acquiredAt = acquiredAt; }

    public String getSerialNo() { return serialNo; }
    public void setSerialNo(String serialNo) { this.serialNo = serialNo; }

    public Integer getRestrictFlag() { return restrictFlag; }
    public void setRestrictFlag(Integer restrictFlag) { this.restrictFlag = restrictFlag; }

    public Integer getLabEnabled() { return labEnabled; }
    public void setLabEnabled(Integer labEnabled) { this.labEnabled = labEnabled; }

    public Integer getModelEnabled() { return modelEnabled; }
    public void setModelEnabled(Integer modelEnabled) { this.modelEnabled = modelEnabled; }

    public Integer getCategoryEnabled() { return categoryEnabled; }
    public void setCategoryEnabled(Integer categoryEnabled) { this.categoryEnabled = categoryEnabled; }

    public Integer getActiveBorrows() { return activeBorrows; }
    public void setActiveBorrows(Integer activeBorrows) { this.activeBorrows = activeBorrows; }

    public Integer getPendingReturns() { return pendingReturns; }
    public void setPendingReturns(Integer pendingReturns) { this.pendingReturns = pendingReturns; }

    public Integer getOpenReports() { return openReports; }
    public void setOpenReports(Integer openReports) { this.openReports = openReports; }

    public String getItemCode() { return itemCode; }
    public void setItemCode(String itemCode) { this.itemCode = itemCode; }

    public String getConsumableName() { return consumableName; }
    public void setConsumableName(String consumableName) { this.consumableName = consumableName; }

    public String getSpecification() { return specification; }
    public void setSpecification(String specification) { this.specification = specification; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public Long getConsumableCategoryId() { return consumableCategoryId; }
    public void setConsumableCategoryId(Long consumableCategoryId) { this.consumableCategoryId = consumableCategoryId; }

    public String getConsumableCategoryName() { return consumableCategoryName; }
    public void setConsumableCategoryName(String consumableCategoryName) { this.consumableCategoryName = consumableCategoryName; }

    public Long getStock() { return stock; }
    public void setStock(Long stock) { this.stock = stock; }

    public Long getWarningThreshold() { return warningThreshold; }
    public void setWarningThreshold(Long warningThreshold) { this.warningThreshold = warningThreshold; }

    public String getConsumableRemark() { return consumableRemark; }
    public void setConsumableRemark(String consumableRemark) { this.consumableRemark = consumableRemark; }

    public LocalDateTime getConsumableCreatedAt() { return consumableCreatedAt; }
    public void setConsumableCreatedAt(LocalDateTime consumableCreatedAt) { this.consumableCreatedAt = consumableCreatedAt; }

    public LocalDateTime getConsumableUpdatedAt() { return consumableUpdatedAt; }
    public void setConsumableUpdatedAt(LocalDateTime consumableUpdatedAt) { this.consumableUpdatedAt = consumableUpdatedAt; }

    public Integer getConsumableStatus() { return consumableStatus; }
    public void setConsumableStatus(Integer consumableStatus) { this.consumableStatus = consumableStatus; }

    /** 台账指向哪一类资产：设备侧有 id 就是 DEVICE，否则 CONSUMABLE（两者恰一，由 ck_ledger_target_xor 保证）。 */
    public String assetType() {
        return assetDeviceId != null ? "DEVICE" : "CONSUMABLE";
    }
}