package com.labasset.consumable;

import java.time.LocalDateTime;

/**
 * 耗材目录的读模型（S32）。字段与 {@code ConsumableQuery} 的筛选口径一一对应，
 * {@code unitLocked} 由 SQL 侧按「申请明细 / 入库明细 / 发放明细」三处事实算出，不在 Java 里二次推断。
 */
public class ConsumableRow {

    private Long id;
    private String itemCode;
    private String name;
    private Long labId;
    private String labName;
    private Long consumableCategoryId;
    private String categoryName;
    private String specification;
    private String unit;
    private Long stock;
    private Long warningThreshold;
    private Integer enabled;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private boolean unitLocked;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getItemCode() {
        return itemCode;
    }

    public void setItemCode(String itemCode) {
        this.itemCode = itemCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getLabId() {
        return labId;
    }

    public void setLabId(Long labId) {
        this.labId = labId;
    }

    public String getLabName() {
        return labName;
    }

    public void setLabName(String labName) {
        this.labName = labName;
    }

    public Long getConsumableCategoryId() {
        return consumableCategoryId;
    }

    public void setConsumableCategoryId(Long consumableCategoryId) {
        this.consumableCategoryId = consumableCategoryId;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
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

    public Long getStock() {
        return stock;
    }

    public void setStock(Long stock) {
        this.stock = stock;
    }

    public Long getWarningThreshold() {
        return warningThreshold;
    }

    public void setWarningThreshold(Long warningThreshold) {
        this.warningThreshold = warningThreshold;
    }

    public Integer getEnabled() {
        return enabled;
    }

    public void setEnabled(Integer enabled) {
        this.enabled = enabled;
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

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public boolean isUnitLocked() {
        return unitLocked;
    }

    public void setUnitLocked(boolean unitLocked) {
        this.unitLocked = unitLocked;
    }
}