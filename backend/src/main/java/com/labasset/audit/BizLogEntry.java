package com.labasset.audit;

import java.time.LocalDateTime;

/**
 * biz_log（T03）的写入投影（S17）。
 *
 * 只装「写进去」需要的列：前后值不单独建列，统一塞进 detail_json，原文只在受控追溯时读，
 * 业务日志查询接口只输出脱敏投影（API-093 明确禁止把 before/after 直接吐给前端）。
 */
public class BizLogEntry {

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

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getActorId() { return actorId; }
    public void setActorId(Long actorId) { this.actorId = actorId; }
    public String getActorNameSnapshot() { return actorNameSnapshot; }
    public void setActorNameSnapshot(String actorNameSnapshot) { this.actorNameSnapshot = actorNameSnapshot; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getObjectType() { return objectType; }
    public void setObjectType(String objectType) { this.objectType = objectType; }
    public Long getObjectId() { return objectId; }
    public void setObjectId(Long objectId) { this.objectId = objectId; }
    public String getObjectLabelSnapshot() { return objectLabelSnapshot; }
    public void setObjectLabelSnapshot(String objectLabelSnapshot) { this.objectLabelSnapshot = objectLabelSnapshot; }
    public Long getLabIdSnapshot() { return labIdSnapshot; }
    public void setLabIdSnapshot(Long labIdSnapshot) { this.labIdSnapshot = labIdSnapshot; }
    public String getLabNameSnapshot() { return labNameSnapshot; }
    public void setLabNameSnapshot(String labNameSnapshot) { this.labNameSnapshot = labNameSnapshot; }
    public String getDetailJson() { return detailJson; }
    public void setDetailJson(String detailJson) { this.detailJson = detailJson; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }
}
