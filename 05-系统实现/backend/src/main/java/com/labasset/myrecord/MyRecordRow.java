package com.labasset.myrecord;

import java.time.LocalDateTime;

/** `biz_log` 一行的只读投影（T03）。快照列直接用，不回查源对象。 */
public class MyRecordRow {

    private long id;
    private String objectType;
    private Long objectId;
    private String label;
    private Long labId;
    private String action;
    private long actorId;
    private String actorName;
    private LocalDateTime occurredAt;
    private String detailJson;
    private String detailPath;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getObjectType() { return objectType; }
    public void setObjectType(String objectType) { this.objectType = objectType; }

    public Long getObjectId() { return objectId; }
    public void setObjectId(Long objectId) { this.objectId = objectId; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }

    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }

    public long getActorId() { return actorId; }
    public void setActorId(long actorId) { this.actorId = actorId; }

    public String getActorName() { return actorName; }
    public void setActorName(String actorName) { this.actorName = actorName; }

    public LocalDateTime getOccurredAt() { return occurredAt; }
    public void setOccurredAt(LocalDateTime occurredAt) { this.occurredAt = occurredAt; }

    public String getDetailJson() { return detailJson; }
    public void setDetailJson(String detailJson) { this.detailJson = detailJson; }

    public String getDetailPath() { return detailPath; }
    public void setDetailPath(String detailPath) { this.detailPath = detailPath; }
}
