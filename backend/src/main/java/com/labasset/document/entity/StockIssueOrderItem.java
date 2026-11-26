package com.labasset.document.entity;

import java.time.LocalDateTime;


/**
 * 对应表 `stock_issue_order_item`（S05 补齐）。字段按 information_schema 实际列生成，未手工增删。
 *
 * 时间字段按 UTC 语义读写；连接必须固定 +00:00。
 */
public class StockIssueOrderItem {

    private Long id;
    private Long stockIssueOrderId;
    private Long consumableApplyItemId;
    private Long consumableId;
    private Integer quantity;
    private String consumableNameSnapshot;
    private String specificationSnapshot;
    private String unitSnapshot;
    private String categoryNameSnapshot;
    private String remark;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getStockIssueOrderId() {
        return stockIssueOrderId;
    }

    public void setStockIssueOrderId(Long stockIssueOrderId) {
        this.stockIssueOrderId = stockIssueOrderId;
    }

    public Long getConsumableApplyItemId() {
        return consumableApplyItemId;
    }

    public void setConsumableApplyItemId(Long consumableApplyItemId) {
        this.consumableApplyItemId = consumableApplyItemId;
    }

    public Long getConsumableId() {
        return consumableId;
    }

    public void setConsumableId(Long consumableId) {
        this.consumableId = consumableId;
    }

    public Integer getQuantity() {
        return quantity;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public String getConsumableNameSnapshot() {
        return consumableNameSnapshot;
    }

    public void setConsumableNameSnapshot(String consumableNameSnapshot) {
        this.consumableNameSnapshot = consumableNameSnapshot;
    }

    public String getSpecificationSnapshot() {
        return specificationSnapshot;
    }

    public void setSpecificationSnapshot(String specificationSnapshot) {
        this.specificationSnapshot = specificationSnapshot;
    }

    public String getUnitSnapshot() {
        return unitSnapshot;
    }

    public void setUnitSnapshot(String unitSnapshot) {
        this.unitSnapshot = unitSnapshot;
    }

    public String getCategoryNameSnapshot() {
        return categoryNameSnapshot;
    }

    public void setCategoryNameSnapshot(String categoryNameSnapshot) {
        this.categoryNameSnapshot = categoryNameSnapshot;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

}
