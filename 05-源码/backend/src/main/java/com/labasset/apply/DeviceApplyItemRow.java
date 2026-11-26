package com.labasset.apply;

import java.time.LocalDateTime;

/** 申请明细读模型（S21）：明细自身的快照列 + 设备现状 + 借用/归还事实，供派生 `status`。 */
public class DeviceApplyItemRow {

    private Long id;
    private Long deviceApplyId;
    private Integer lineNo;
    private Long assetDeviceId;
    private String assetNoSnapshot;
    private String deviceNameSnapshot;
    private String modelNameSnapshot;
    private String categoryNameSnapshot;
    private String specificationSnapshot;
    private Long deviceLabId;
    private String deviceLabName;
    private Long categoryId;
    private String categoryName;
    private Long borrowId;
    private LocalDateTime borrowedAt;
    private LocalDateTime borrowEndedAt;
    private Long pendingReturnId;
    private Long lastReturnId;
    private String lastReturnStatus;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getDeviceApplyId() { return deviceApplyId; }
    public void setDeviceApplyId(Long deviceApplyId) { this.deviceApplyId = deviceApplyId; }
    public Integer getLineNo() { return lineNo; }
    public void setLineNo(Integer lineNo) { this.lineNo = lineNo; }
    public Long getAssetDeviceId() { return assetDeviceId; }
    public void setAssetDeviceId(Long assetDeviceId) { this.assetDeviceId = assetDeviceId; }
    public String getAssetNoSnapshot() { return assetNoSnapshot; }
    public void setAssetNoSnapshot(String assetNoSnapshot) { this.assetNoSnapshot = assetNoSnapshot; }
    public String getDeviceNameSnapshot() { return deviceNameSnapshot; }
    public void setDeviceNameSnapshot(String deviceNameSnapshot) { this.deviceNameSnapshot = deviceNameSnapshot; }
    public String getModelNameSnapshot() { return modelNameSnapshot; }
    public void setModelNameSnapshot(String modelNameSnapshot) { this.modelNameSnapshot = modelNameSnapshot; }
    public String getCategoryNameSnapshot() { return categoryNameSnapshot; }
    public void setCategoryNameSnapshot(String categoryNameSnapshot) { this.categoryNameSnapshot = categoryNameSnapshot; }
    public String getSpecificationSnapshot() { return specificationSnapshot; }
    public void setSpecificationSnapshot(String specificationSnapshot) { this.specificationSnapshot = specificationSnapshot; }
    public Long getDeviceLabId() { return deviceLabId; }
    public void setDeviceLabId(Long deviceLabId) { this.deviceLabId = deviceLabId; }
    public String getDeviceLabName() { return deviceLabName; }
    public void setDeviceLabName(String deviceLabName) { this.deviceLabName = deviceLabName; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public Long getBorrowId() { return borrowId; }
    public void setBorrowId(Long borrowId) { this.borrowId = borrowId; }
    public LocalDateTime getBorrowedAt() { return borrowedAt; }
    public void setBorrowedAt(LocalDateTime borrowedAt) { this.borrowedAt = borrowedAt; }
    public LocalDateTime getBorrowEndedAt() { return borrowEndedAt; }
    public void setBorrowEndedAt(LocalDateTime borrowEndedAt) { this.borrowEndedAt = borrowEndedAt; }
    public Long getPendingReturnId() { return pendingReturnId; }
    public void setPendingReturnId(Long pendingReturnId) { this.pendingReturnId = pendingReturnId; }
    public Long getLastReturnId() { return lastReturnId; }
    public void setLastReturnId(Long lastReturnId) { this.lastReturnId = lastReturnId; }
    public String getLastReturnStatus() { return lastReturnStatus; }
    public void setLastReturnStatus(String lastReturnStatus) { this.lastReturnStatus = lastReturnStatus; }
}
