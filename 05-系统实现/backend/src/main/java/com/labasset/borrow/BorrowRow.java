package com.labasset.borrow;

import java.time.LocalDateTime;

/**
 * 借用读模型的一行（S28）：借用记录 + 源申请单 + 设备快照 + 设备当前事实。
 *
 * <p>设备当前状态（borrowState/repairRestricted/canBorrow/displayStatus）不在这里判定，
 * 由 {@link com.labasset.device.DeviceAvailability} 用这里带回的原始量算——规则只有那一处。
 */
public class BorrowRow {

    private Long id;
    private Long applyId;
    private Long applyItemId;
    private Long labId;
    private String applyNo;
    private Long borrowerId;
    private String borrowerName;
    private Long lenderId;
    private String lenderName;
    private LocalDateTime borrowedAt;
    private LocalDateTime endedAt;
    private LocalDateTime expectedReturnAt;

    private Long deviceId;
    private String assetNo;
    private String deviceName;
    private String labName;
    private Long categoryId;
    private String categoryName;
    private String modelName;
    private String specification;

    private Long returnId;
    private String returnStatus;

    private Integer activeBorrows;
    private Integer pendingReturns;
    private Integer openReports;
    private Integer restrictFlag;
    private Integer labEnabled;
    private Integer modelEnabled;
    private Integer categoryEnabled;

    /** 借用自身的三态：退回的记录与设备当前状态是两回事。 */
    private String state;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getApplyId() { return applyId; }
    public void setApplyId(Long applyId) { this.applyId = applyId; }
    public Long getApplyItemId() { return applyItemId; }
    public void setApplyItemId(Long applyItemId) { this.applyItemId = applyItemId; }
    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }
    public String getApplyNo() { return applyNo; }
    public void setApplyNo(String applyNo) { this.applyNo = applyNo; }
    public Long getBorrowerId() { return borrowerId; }
    public void setBorrowerId(Long borrowerId) { this.borrowerId = borrowerId; }
    public String getBorrowerName() { return borrowerName; }
    public void setBorrowerName(String borrowerName) { this.borrowerName = borrowerName; }
    public Long getLenderId() { return lenderId; }
    public void setLenderId(Long lenderId) { this.lenderId = lenderId; }
    public String getLenderName() { return lenderName; }
    public void setLenderName(String lenderName) { this.lenderName = lenderName; }
    public LocalDateTime getBorrowedAt() { return borrowedAt; }
    public void setBorrowedAt(LocalDateTime borrowedAt) { this.borrowedAt = borrowedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
    public void setEndedAt(LocalDateTime endedAt) { this.endedAt = endedAt; }
    public LocalDateTime getExpectedReturnAt() { return expectedReturnAt; }
    public void setExpectedReturnAt(LocalDateTime expectedReturnAt) { this.expectedReturnAt = expectedReturnAt; }
    public Long getDeviceId() { return deviceId; }
    public void setDeviceId(Long deviceId) { this.deviceId = deviceId; }
    public String getAssetNo() { return assetNo; }
    public void setAssetNo(String assetNo) { this.assetNo = assetNo; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public String getLabName() { return labName; }
    public void setLabName(String labName) { this.labName = labName; }
    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getModelName() { return modelName; }
    public void setModelName(String modelName) { this.modelName = modelName; }
    public String getSpecification() { return specification; }
    public void setSpecification(String specification) { this.specification = specification; }
    public Long getReturnId() { return returnId; }
    public void setReturnId(Long returnId) { this.returnId = returnId; }
    public String getReturnStatus() { return returnStatus; }
    public void setReturnStatus(String returnStatus) { this.returnStatus = returnStatus; }
    public Integer getActiveBorrows() { return activeBorrows; }
    public void setActiveBorrows(Integer activeBorrows) { this.activeBorrows = activeBorrows; }
    public Integer getPendingReturns() { return pendingReturns; }
    public void setPendingReturns(Integer pendingReturns) { this.pendingReturns = pendingReturns; }
    public Integer getOpenReports() { return openReports; }
    public void setOpenReports(Integer openReports) { this.openReports = openReports; }
    public Integer getRestrictFlag() { return restrictFlag; }
    public void setRestrictFlag(Integer restrictFlag) { this.restrictFlag = restrictFlag; }
    public Integer getLabEnabled() { return labEnabled; }
    public void setLabEnabled(Integer labEnabled) { this.labEnabled = labEnabled; }
    public Integer getModelEnabled() { return modelEnabled; }
    public void setModelEnabled(Integer modelEnabled) { this.modelEnabled = modelEnabled; }
    public Integer getCategoryEnabled() { return categoryEnabled; }
    public void setCategoryEnabled(Integer categoryEnabled) { this.categoryEnabled = categoryEnabled; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
}
