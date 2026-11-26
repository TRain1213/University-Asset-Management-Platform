package com.labasset.apply;

import java.time.LocalDateTime;

/**
 * 申请单读模型（S21）：原始列 + 聚合量 + 已派生的 `progress`/`executionStatus`。
 *
 * <p>MyBatis 按 getter/setter 填充（不依赖 record 构造器），字段名与 SQL 别名一一对应。
 */
public class DeviceApplyRow {

    private Long id;
    private String applyNo;
    private Long applicantId;
    private String applicantName;
    private Long labId;
    private String labNameSnapshot;
    private String purpose;
    private LocalDateTime expectedReturnAt;
    private LocalDateTime submittedAt;
    private String status;
    private Integer itemCount;
    private Integer borrowCount;
    private Integer returnedCount;
    private LocalDateTime lentAt;
    private Long auditId;
    private String auditDecision;
    private String auditOpinion;
    private Long reviewerId;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String progress;
    private String executionStatus;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getApplyNo() { return applyNo; }
    public void setApplyNo(String applyNo) { this.applyNo = applyNo; }
    public Long getApplicantId() { return applicantId; }
    public void setApplicantId(Long applicantId) { this.applicantId = applicantId; }
    public String getApplicantName() { return applicantName; }
    public void setApplicantName(String applicantName) { this.applicantName = applicantName; }
    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }
    public String getLabNameSnapshot() { return labNameSnapshot; }
    public void setLabNameSnapshot(String labNameSnapshot) { this.labNameSnapshot = labNameSnapshot; }
    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }
    public LocalDateTime getExpectedReturnAt() { return expectedReturnAt; }
    public void setExpectedReturnAt(LocalDateTime expectedReturnAt) { this.expectedReturnAt = expectedReturnAt; }
    public LocalDateTime getSubmittedAt() { return submittedAt; }
    public void setSubmittedAt(LocalDateTime submittedAt) { this.submittedAt = submittedAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getItemCount() { return itemCount; }
    public void setItemCount(Integer itemCount) { this.itemCount = itemCount; }
    public Integer getBorrowCount() { return borrowCount; }
    public void setBorrowCount(Integer borrowCount) { this.borrowCount = borrowCount; }
    public Integer getReturnedCount() { return returnedCount; }
    public void setReturnedCount(Integer returnedCount) { this.returnedCount = returnedCount; }
    public LocalDateTime getLentAt() { return lentAt; }
    public void setLentAt(LocalDateTime lentAt) { this.lentAt = lentAt; }
    public Long getAuditId() { return auditId; }
    public void setAuditId(Long auditId) { this.auditId = auditId; }
    public String getAuditDecision() { return auditDecision; }
    public void setAuditDecision(String auditDecision) { this.auditDecision = auditDecision; }
    public String getAuditOpinion() { return auditOpinion; }
    public void setAuditOpinion(String auditOpinion) { this.auditOpinion = auditOpinion; }
    public Long getReviewerId() { return reviewerId; }
    public void setReviewerId(Long reviewerId) { this.reviewerId = reviewerId; }
    public String getReviewerName() { return reviewerName; }
    public void setReviewerName(String reviewerName) { this.reviewerName = reviewerName; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getProgress() { return progress; }
    public void setProgress(String progress) { this.progress = progress; }
    public String getExecutionStatus() { return executionStatus; }
    public void setExecutionStatus(String executionStatus) { this.executionStatus = executionStatus; }
}
