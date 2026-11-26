package com.labasset.document.entity;

import java.math.BigDecimal;

import java.time.LocalDateTime;

/**
 * 对应表 `device_repair_record`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class DeviceRepairRecord {

    private Long id;
    private Long repairReportId;
    private String repairerName;
    private Long handledBy;
    private String result;
    private String processNote;
    private java.math.BigDecimal cost;
    private LocalDateTime finishedAt;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRepairReportId() {
        return repairReportId;
    }

    public void setRepairReportId(Long repairReportId) {
        this.repairReportId = repairReportId;
    }

    public String getRepairerName() {
        return repairerName;
    }

    public void setRepairerName(String repairerName) {
        this.repairerName = repairerName;
    }

    public Long getHandledBy() {
        return handledBy;
    }

    public void setHandledBy(Long handledBy) {
        this.handledBy = handledBy;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getProcessNote() {
        return processNote;
    }

    public void setProcessNote(String processNote) {
        this.processNote = processNote;
    }

    public java.math.BigDecimal getCost() {
        return cost;
    }

    public void setCost(java.math.BigDecimal cost) {
        this.cost = cost;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(LocalDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

}
