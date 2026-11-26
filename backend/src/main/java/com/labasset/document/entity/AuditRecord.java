package com.labasset.document.entity;

import java.time.LocalDateTime;

/**
 * 对应表 `audit_record`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class AuditRecord {

    private Long id;
    private Long deviceApplyId;
    private Long consumableApplyId;
    private Long reviewerId;
    private String decision;
    private String reason;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getDeviceApplyId() {
        return deviceApplyId;
    }

    public void setDeviceApplyId(Long deviceApplyId) {
        this.deviceApplyId = deviceApplyId;
    }

    public Long getConsumableApplyId() {
        return consumableApplyId;
    }

    public void setConsumableApplyId(Long consumableApplyId) {
        this.consumableApplyId = consumableApplyId;
    }

    public Long getReviewerId() {
        return reviewerId;
    }

    public void setReviewerId(Long reviewerId) {
        this.reviewerId = reviewerId;
    }

    public String getDecision() {
        return decision;
    }

    public void setDecision(String decision) {
        this.decision = decision;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

}
