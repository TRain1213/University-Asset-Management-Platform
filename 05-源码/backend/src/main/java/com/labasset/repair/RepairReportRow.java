package com.labasset.repair;

import java.time.LocalDateTime;

/**
 * 报修单读模型行（列表与详情共用）。
 */
public class RepairReportRow {

    private Long id;
    private String reportNo;
    private Long labId;
    private String labName;
    private Long deviceId;
    private String assetNo;
    private String deviceName;
    private Long reporterId;
    private String reporterName;
    private Long sourceReturnId;
    private String faultDescription;
    private String status;
    private LocalDateTime reportedAt;
    private LocalDateTime processingAt;
    private String processRemark;
    private LocalDateTime completedAt;
    private Long finalRecordId;
    private String repairerName;
    private String result;
    private String resultDescription;
    private String cost;
    private Long recordHandlerId;
    private String recordHandlerName;
    private LocalDateTime finishedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getReportNo() { return reportNo; }
    public void setReportNo(String reportNo) { this.reportNo = reportNo; }
    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }
    public String getLabName() { return labName; }
    public void setLabName(String labName) { this.labName = labName; }
    public Long getDeviceId() { return deviceId; }
    public void setDeviceId(Long deviceId) { this.deviceId = deviceId; }
    public String getAssetNo() { return assetNo; }
    public void setAssetNo(String assetNo) { this.assetNo = assetNo; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public Long getReporterId() { return reporterId; }
    public void setReporterId(Long reporterId) { this.reporterId = reporterId; }
    public String getReporterName() { return reporterName; }
    public void setReporterName(String reporterName) { this.reporterName = reporterName; }
    public Long getSourceReturnId() { return sourceReturnId; }
    public void setSourceReturnId(Long sourceReturnId) { this.sourceReturnId = sourceReturnId; }
    public String getFaultDescription() { return faultDescription; }
    public void setFaultDescription(String faultDescription) { this.faultDescription = faultDescription; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getReportedAt() { return reportedAt; }
    public void setReportedAt(LocalDateTime reportedAt) { this.reportedAt = reportedAt; }
    public LocalDateTime getProcessingAt() { return processingAt; }
    public void setProcessingAt(LocalDateTime processingAt) { this.processingAt = processingAt; }
    public String getProcessRemark() { return processRemark; }
    public void setProcessRemark(String processRemark) { this.processRemark = processRemark; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public Long getFinalRecordId() { return finalRecordId; }
    public void setFinalRecordId(Long finalRecordId) { this.finalRecordId = finalRecordId; }
    public String getRepairerName() { return repairerName; }
    public void setRepairerName(String repairerName) { this.repairerName = repairerName; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
    public String getResultDescription() { return resultDescription; }
    public void setResultDescription(String resultDescription) { this.resultDescription = resultDescription; }
    public String getCost() { return cost; }
    public void setCost(String cost) { this.cost = cost; }
    public Long getRecordHandlerId() { return recordHandlerId; }
    public void setRecordHandlerId(Long recordHandlerId) { this.recordHandlerId = recordHandlerId; }
    public String getRecordHandlerName() { return recordHandlerName; }
    public void setRecordHandlerName(String recordHandlerName) { this.recordHandlerName = recordHandlerName; }
    public LocalDateTime getFinishedAt() { return finishedAt; }
    public void setFinishedAt(LocalDateTime finishedAt) { this.finishedAt = finishedAt; }
}