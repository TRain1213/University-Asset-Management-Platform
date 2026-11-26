package com.labasset.document.entity;

import java.time.LocalDateTime;

/**
 * 对应表 `biz_log`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class BizLog {

    private Long id;
    private Long actorId;
    private String actorNameSnapshot;
    private String action;
    private String objectType;
    private Long objectId;
    private String objectLabelSnapshot;
    private Long labIdSnapshot;
    private String labNameSnapshot;
    private String detailJson;
    private LocalDateTime occurredAt;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getActorId() {
        return actorId;
    }

    public void setActorId(Long actorId) {
        this.actorId = actorId;
    }

    public String getActorNameSnapshot() {
        return actorNameSnapshot;
    }

    public void setActorNameSnapshot(String actorNameSnapshot) {
        this.actorNameSnapshot = actorNameSnapshot;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getObjectType() {
        return objectType;
    }

    public void setObjectType(String objectType) {
        this.objectType = objectType;
    }

    public Long getObjectId() {
        return objectId;
    }

    public void setObjectId(Long objectId) {
        this.objectId = objectId;
    }

    public String getObjectLabelSnapshot() {
        return objectLabelSnapshot;
    }

    public void setObjectLabelSnapshot(String objectLabelSnapshot) {
        this.objectLabelSnapshot = objectLabelSnapshot;
    }

    public Long getLabIdSnapshot() {
        return labIdSnapshot;
    }

    public void setLabIdSnapshot(Long labIdSnapshot) {
        this.labIdSnapshot = labIdSnapshot;
    }

    public String getLabNameSnapshot() {
        return labNameSnapshot;
    }

    public void setLabNameSnapshot(String labNameSnapshot) {
        this.labNameSnapshot = labNameSnapshot;
    }

    public String getDetailJson() {
        return detailJson;
    }

    public void setDetailJson(String detailJson) {
        this.detailJson = detailJson;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

}
