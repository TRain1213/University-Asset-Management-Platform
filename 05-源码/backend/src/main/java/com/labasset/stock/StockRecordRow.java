package com.labasset.stock;

import java.time.LocalDateTime;

/** 库存流水行投影：库存身份与实验室取自来源头/明细，名称与单位取明细快照。 */
public class StockRecordRow {

    private long id;
    private long labId;
    private String labName;
    private long consumableId;
    private String itemCode;
    private long categoryId;
    private String consumableName;
    private String specification;
    private String unit;
    private String categoryName;
    private String direction;
    private long quantityDelta;
    private long stockBefore;
    private long stockAfter;
    private Long inboundItemId;
    private Long issueItemId;
    private long operatorId;
    private String operatorName;
    private LocalDateTime occurredAt;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public long getLabId() {
        return labId;
    }

    public void setLabId(long labId) {
        this.labId = labId;
    }

    public String getLabName() {
        return labName;
    }

    public void setLabName(String labName) {
        this.labName = labName;
    }

    public long getConsumableId() {
        return consumableId;
    }

    public void setConsumableId(long consumableId) {
        this.consumableId = consumableId;
    }

    public String getItemCode() {
        return itemCode;
    }

    public void setItemCode(String itemCode) {
        this.itemCode = itemCode;
    }

    public long getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(long categoryId) {
        this.categoryId = categoryId;
    }

    public String getConsumableName() {
        return consumableName;
    }

    public void setConsumableName(String consumableName) {
        this.consumableName = consumableName;
    }

    public String getSpecification() {
        return specification;
    }

    public void setSpecification(String specification) {
        this.specification = specification;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }

    public long getQuantityDelta() {
        return quantityDelta;
    }

    public void setQuantityDelta(long quantityDelta) {
        this.quantityDelta = quantityDelta;
    }

    public long getStockBefore() {
        return stockBefore;
    }

    public void setStockBefore(long stockBefore) {
        this.stockBefore = stockBefore;
    }

    public long getStockAfter() {
        return stockAfter;
    }

    public void setStockAfter(long stockAfter) {
        this.stockAfter = stockAfter;
    }

    public Long getInboundItemId() {
        return inboundItemId;
    }

    public void setInboundItemId(Long inboundItemId) {
        this.inboundItemId = inboundItemId;
    }

    public Long getIssueItemId() {
        return issueItemId;
    }

    public void setIssueItemId(Long issueItemId) {
        this.issueItemId = issueItemId;
    }

    public long getOperatorId() {
        return operatorId;
    }

    public void setOperatorId(long operatorId) {
        this.operatorId = operatorId;
    }

    public String getOperatorName() {
        return operatorName;
    }

    public void setOperatorName(String operatorName) {
        this.operatorName = operatorName;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(LocalDateTime occurredAt) {
        this.occurredAt = occurredAt;
    }
}