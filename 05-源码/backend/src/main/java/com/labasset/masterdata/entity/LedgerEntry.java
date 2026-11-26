package com.labasset.masterdata.entity;

import java.time.LocalDateTime;

/**
 * E22 资产台账条目，对应表 ledger_entry。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00（见 04-数据库设计/建表.sql 注释）。
 */
public class LedgerEntry {

    private Long id;
    private Long assetDeviceId;
    private Long consumableId;
    private Long responsibleUserId;
    private String remark;
    private Long maintainedBy;
    private LocalDateTime maintainedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getAssetDeviceId() {
        return assetDeviceId;
    }

    public void setAssetDeviceId(Long assetDeviceId) {
        this.assetDeviceId = assetDeviceId;
    }

    public Long getConsumableId() {
        return consumableId;
    }

    public void setConsumableId(Long consumableId) {
        this.consumableId = consumableId;
    }

    public Long getResponsibleUserId() {
        return responsibleUserId;
    }

    public void setResponsibleUserId(Long responsibleUserId) {
        this.responsibleUserId = responsibleUserId;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public Long getMaintainedBy() {
        return maintainedBy;
    }

    public void setMaintainedBy(Long maintainedBy) {
        this.maintainedBy = maintainedBy;
    }

    public LocalDateTime getMaintainedAt() {
        return maintainedAt;
    }

    public void setMaintainedAt(LocalDateTime maintainedAt) {
        this.maintainedAt = maintainedAt;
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
