package com.labasset.stock;

/**
 * 单品目的库存与流水净变动核对行（S38）：一个 SELECT 里同时取当前库存与累计净流水，保证是同一快照。
 */
public class StockReconciliationRow {

    private Long consumableId;
    private Long labId;
    private String labName;
    private String itemCode;
    private String name;
    private String specification;
    private String unit;
    private Long stock;
    private Long ledgerNetChange;

    public Long getConsumableId() { return consumableId; }
    public void setConsumableId(Long consumableId) { this.consumableId = consumableId; }

    public Long getLabId() { return labId; }
    public void setLabId(Long labId) { this.labId = labId; }

    public String getLabName() { return labName; }
    public void setLabName(String labName) { this.labName = labName; }

    public String getItemCode() { return itemCode; }
    public void setItemCode(String itemCode) { this.itemCode = itemCode; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSpecification() { return specification; }
    public void setSpecification(String specification) { this.specification = specification; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public Long getStock() { return stock; }
    public void setStock(Long stock) { this.stock = stock; }

    public Long getLedgerNetChange() { return ledgerNetChange; }
    public void setLedgerNetChange(Long ledgerNetChange) { this.ledgerNetChange = ledgerNetChange; }
}