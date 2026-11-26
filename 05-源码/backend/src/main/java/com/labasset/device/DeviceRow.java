package com.labasset.device;

import java.time.LocalDateTime;

/**
 * 设备列表/详情的一次性投影（S18）。
 *
 * <p>名称与启用标记都是从 {@code sys_lab}、{@code sys_device_model}、{@code sys_device_category} 连出来的，
 * 借用/归还/报修三个计数由相关子查询算，展示态在 SQL 里用 CASE 落成字段——这样筛选 displayStatus 与 canBorrow
 * 才能和分页 COUNT 用同一套判定，不会出现「列表过滤掉了但 total 还算着」。
 */
public class DeviceRow {

    private Long id;
    private String assetNo;
    private String name;
    private Long labId;
    private String labName;
    private Integer labEnabled;
    private Long deviceCategoryId;
    private String categoryName;
    private Integer categoryEnabled;
    private Long deviceModelId;
    private String modelName;
    private Integer modelEnabled;
    private String location;
    private String remark;
    private String serialNo;
    private LocalDateTime acquiredAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer restrictFlag;
    private Integer activeBorrows;
    private Integer pendingReturns;
    private Integer openReports;
    private String borrowState;
    private Integer repairRestricted;
    private String displayStatus;
    private Integer canBorrow;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getAssetNo() { return assetNo; }
    public void setAssetNo(String assetNo) { this.assetNo = assetNo; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }
    public String getLabName() { return labName; }
    public void setLabName(String labName) { this.labName = labName; }
    public Integer getLabEnabled() { return labEnabled; }
    public void setLabEnabled(Integer labEnabled) { this.labEnabled = labEnabled; }
    public Long getDeviceCategoryId() { return deviceCategoryId; }
    public void setDeviceCategoryId(Long deviceCategoryId) { this.deviceCategoryId = deviceCategoryId; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public Integer getCategoryEnabled() { return categoryEnabled; }
    public void setCategoryEnabled(Integer categoryEnabled) { this.categoryEnabled = categoryEnabled; }
    public Long getDeviceModelId() { return deviceModelId; }
    public void setDeviceModelId(Long deviceModelId) { this.deviceModelId = deviceModelId; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public Integer getModelEnabled() { return modelEnabled; }
    public void setModelEnabled(Integer modelEnabled) { this.modelEnabled = modelEnabled; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }
    public String getSerialNo() { return serialNo; }
    public void setSerialNo(String serialNo) { this.serialNo = serialNo; }
    public LocalDateTime getAcquiredAt() { return acquiredAt; }
    public void setAcquiredAt(LocalDateTime acquiredAt) { this.acquiredAt = acquiredAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public Integer getRestrictFlag() { return restrictFlag; }
    public void setRestrictFlag(Integer restrictFlag) { this.restrictFlag = restrictFlag; }
    public Integer getActiveBorrows() { return activeBorrows; }
    public void setActiveBorrows(Integer activeBorrows) { this.activeBorrows = activeBorrows; }
    public Integer getPendingReturns() { return pendingReturns; }
    public void setPendingReturns(Integer pendingReturns) { this.pendingReturns = pendingReturns; }
    public Integer getOpenReports() { return openReports; }
    public void setOpenReports(Integer openReports) { this.openReports = openReports; }
    public String getBorrowState() { return borrowState; }
    public void setBorrowState(String borrowState) { this.borrowState = borrowState; }
    public Integer getRepairRestricted() { return repairRestricted; }
    public void setRepairRestricted(Integer repairRestricted) { this.repairRestricted = repairRestricted; }
    public String getDisplayStatus() { return displayStatus; }
    public void setDisplayStatus(String displayStatus) { this.displayStatus = displayStatus; }
    public Integer getCanBorrow() { return canBorrow; }
    public void setCanBorrow(Integer canBorrow) { this.canBorrow = canBorrow; }
}
