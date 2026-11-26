package com.labasset.returning;

import java.time.LocalDateTime;

/** 归还记录读取行（Mapper 投影：库里原始值，出参由 Service 组装）。 */
public class DeviceReturnRow {

    private Long id;
    private Long borrowId;
    private Long deviceId;
    private Long labId;
    private Long applyId;
    private String applyNo;
    private Long applicantId;
    private String assetNo;
    private String deviceName;
    private Long registrantId;
    private String registrantName;
    private String conditionNote;
    private String status;
    private LocalDateTime submittedAt;
    private Long confirmerId;
    private String confirmerName;
    private LocalDateTime confirmedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getBorrowId() { return borrowId; }
    public void setBorrowId(Long borrowId) { this.borrowId = borrowId; }
    public Long getDeviceId() { return deviceId; }
    public void setDeviceId(Long deviceId) { this.deviceId = deviceId; }
    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }
    public Long getApplyId() { return applyId; }
    public void setApplyId(Long applyId) { this.applyId = applyId; }
    public String getApplyNo() { return applyNo; }
    public void setApplyNo(String applyNo) { this.applyNo = applyNo; }
    public Long getApplicantId() { return applicantId; }
    public void setApplicantId(Long applicantId) { this.applicantId = applicantId; }
    public String getAssetNo() { return assetNo; }
    public void setAssetNo(String assetNo) { this.assetNo = assetNo; }
    public String getDeviceName() { return deviceName; }
    public void setDeviceName(String deviceName) { this.deviceName = deviceName; }
    public Long getRegistrantId() { return registrantId; }
    public void setRegistrantId(Long registrantId) { this.registrantId = registrantId; }
    public String getRegistrantName() { return registrantName; }
    public void setRegistrantName(String registrantName) { this.registrantName = registrantName; }
    public String getConditionNote() { return conditionNote; }
    public void setConditionNote(String conditionNote) { this.conditionNote = conditionNote; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }
    public Long getConfirmerId() { return confirmerId; }
    public void setConfirmerId(Long confirmerId) { this.confirmerId = confirmerId; }
    public String getConfirmerName() { return confirmerName; }
    public void setConfirmerName(String confirmerName) { this.confirmerName = confirmerName; }
    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; }
}
