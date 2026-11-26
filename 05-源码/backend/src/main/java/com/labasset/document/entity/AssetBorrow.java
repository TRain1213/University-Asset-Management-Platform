package com.labasset.document.entity;

import java.time.LocalDateTime;

/**
 * 对应表 `asset_borrow`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class AssetBorrow {

    private Long id;
    private Long deviceApplyItemId;
    private Long assetDeviceId;
    private Long borrowerId;
    private Long borrowedBy;
    private LocalDateTime borrowedAt;
    private LocalDateTime dueAt;
    private LocalDateTime endedAt;
    private Long activeGenerated;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getDeviceApplyItemId() {
        return deviceApplyItemId;
    }

    public void setDeviceApplyItemId(Long deviceApplyItemId) {
        this.deviceApplyItemId = deviceApplyItemId;
    }

    public Long getAssetDeviceId() {
        return assetDeviceId;
    }

    public void setAssetDeviceId(Long assetDeviceId) {
        this.assetDeviceId = assetDeviceId;
    }

    public Long getBorrowerId() {
        return borrowerId;
    }

    public void setBorrowerId(Long borrowerId) {
        this.borrowerId = borrowerId;
    }

    public Long getBorrowedBy() {
        return borrowedBy;
    }

    public void setBorrowedBy(Long borrowedBy) {
        this.borrowedBy = borrowedBy;
    }

    public LocalDateTime getBorrowedAt() {
        return borrowedAt;
    }

    public void setBorrowedAt(LocalDateTime borrowedAt) {
        this.borrowedAt = borrowedAt;
    }

    public LocalDateTime getDueAt() {
        return dueAt;
    }

    public void setDueAt(LocalDateTime dueAt) {
        this.dueAt = dueAt;
    }

    public LocalDateTime getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(LocalDateTime endedAt) {
        this.endedAt = endedAt;
    }

    public Long getActiveGenerated() {
        return activeGenerated;
    }

    public void setActiveGenerated(Long activeGenerated) {
        this.activeGenerated = activeGenerated;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

}
