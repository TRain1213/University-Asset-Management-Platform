package com.labasset.stats;

/**
 * 按品目分行的领用统计（S40，契约 `ItemStatsRow`）。
 *
 * <p>`issuedQuantity` 是区间内**实发数量之和**，`detailRowCount` 是同一区间内的发放明细条数——
 * 两个数不能互相替代。`currentStock` 是该品目此刻的库存（不是区间末的库存，系统不存历史库存快照）。
 */
public class ItemStatsRow {

    private Long consumableId;
    private String itemCode;

    public String getItemCode() { return itemCode; }
    public void setItemCode(String itemCode) { this.itemCode = itemCode; }
    private String name;
    private String specification;
    private String unit;
    private Long labId;
    private String labNameSnapshot;
    private Long categoryId;
    private String categoryNameSnapshot;
    private Long currentStock;
    private Long detailRowCount;
    private Long issuedQuantity;

    public Long getConsumableId() { return consumableId; }
    public void setConsumableId(Long consumableId) { this.consumableId = consumableId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSpecification() { return specification; }
    public void setSpecification(String specification) { this.specification = specification; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }

    public String getLabNameSnapshot() { return labNameSnapshot; }
    public void setLabNameSnapshot(String labNameSnapshot) { this.labNameSnapshot = labNameSnapshot; }

    public Long getCategoryId() { return categoryId; }
    public void setCategoryId(Long categoryId) { this.categoryId = categoryId; }

    public String getCategoryNameSnapshot() { return categoryNameSnapshot; }
    public void setCategoryNameSnapshot(String categoryNameSnapshot) { this.categoryNameSnapshot = categoryNameSnapshot; }

    public Long getCurrentStock() { return currentStock; }
    public void setCurrentStock(Long currentStock) { this.currentStock = currentStock; }

    public Long getDetailRowCount() { return detailRowCount; }
    public void setDetailRowCount(Long detailRowCount) { this.detailRowCount = detailRowCount; }

    public Long getIssuedQuantity() { return issuedQuantity; }
    public void setIssuedQuantity(Long issuedQuantity) { this.issuedQuantity = issuedQuantity; }
}