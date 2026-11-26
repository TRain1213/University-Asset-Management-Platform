package com.labasset.document.entity;

import java.time.LocalDateTime;

/**
 * 对应表 `stock_record`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class StockRecord {

    private Long id;
    private Long consumableId;
    private Long stockInOrderItemId;
    private Long stockIssueOrderItemId;
    private String direction;
    private Long quantityDelta;
    private Long stockBefore;
    private Long stockAfter;
    private Long operatedBy;
    private LocalDateTime occurredAt;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getConsumableId() {
        return consumableId;
    }

    public void setConsumableId(Long consumableId) {
        this.consumableId = consumableId;
    }

    public Long getStockInOrderItemId() {
        return stockInOrderItemId;
    }

    public void setStockInOrderItemId(Long stockInOrderItemId) {
        this.stockInOrderItemId = stockInOrderItemId;
    }

    public Long getStockIssueOrderItemId() {
        return stockIssueOrderItemId;
    }

    public void setStockIssueOrderItemId(Long stockIssueOrderItemId) {
        this.stockIssueOrderItemId = stockIssueOrderItemId;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }

    public Long getQuantityDelta() {
        return quantityDelta;
    }

    public void setQuantityDelta(Long quantityDelta) {
        this.quantityDelta = quantityDelta;
    }

    public Long getStockBefore() {
        return stockBefore;
    }

    public void setStockBefore(Long stockBefore) {
        this.stockBefore = stockBefore;
    }

    public Long getStockAfter() {
        return stockAfter;
    }

    public void setStockAfter(Long stockAfter) {
        this.stockAfter = stockAfter;
    }

    public Long getOperatedBy() {
        return operatedBy;
    }

    public void setOperatedBy(Long operatedBy) {
        this.operatedBy = operatedBy;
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
