package com.labasset.document.entity;

import java.time.LocalDateTime;

/**
 * 对应表 `device_repair_report`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class DeviceRepairReport {

    private Long id;
    private String reportNo;
    private Long assetDeviceId;
    private Long labId;
    private Long reporterId;
    private Long sourceReturnId;
    private String deviceNameSnapshot;
    private String labNameSnapshot;
    private String faultDescription;
    private LocalDateTime reportedAt;
    private String status;
    private LocalDateTime closedAt;
    private Long openDeviceGenerated;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getReportNo() {
        return reportNo;
    }

    public void setReportNo(String reportNo) {
        this.reportNo = reportNo;
    }

    public Long getAssetDeviceId() {
        return assetDeviceId;
    }

    public void setAssetDeviceId(Long assetDeviceId) {
        this.assetDeviceId = assetDeviceId;
    }

    public Long getLabId() {
        return labId;
    }

    public void setLabId(Long labId) {
        this.labId = labId;
    }

    public Long getReporterId() {
        return reporterId;
    }

    public void setReporterId(Long reporterId) {
        this.reporterId = reporterId;
    }

    public Long getSourceReturnId() {
        return sourceReturnId;
    }

    public void setSourceReturnId(Long sourceReturnId) {
        this.sourceReturnId = sourceReturnId;
    }

    public String getDeviceNameSnapshot() {
        return deviceNameSnapshot;
    }

    public void setDeviceNameSnapshot(String deviceNameSnapshot) {
        this.deviceNameSnapshot = deviceNameSnapshot;
    }

    public String getLabNameSnapshot() {
        return labNameSnapshot;
    }

    public void setLabNameSnapshot(String labNameSnapshot) {
        this.labNameSnapshot = labNameSnapshot;
    }

    public String getFaultDescription() {
        return faultDescription;
    }

    public void setFaultDescription(String faultDescription) {
        this.faultDescription = faultDescription;
    }

    public LocalDateTime getReportedAt() {
        return reportedAt;
    }

    public void setReportedAt(LocalDateTime reportedAt) {
        this.reportedAt = reportedAt;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(LocalDateTime closedAt) {
        this.closedAt = closedAt;
    }

    public Long getOpenDeviceGenerated() {
        return openDeviceGenerated;
    }

    public void setOpenDeviceGenerated(Long openDeviceGenerated) {
        this.openDeviceGenerated = openDeviceGenerated;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

}
