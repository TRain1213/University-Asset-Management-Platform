package com.labasset.stock;

import java.util.List;

/**
 * 核对结果投影（S38，契约 `StockReconciliation`）。
 *
 * <p>{@code ledgerNetChange} 是 `COALESCE(SUM(quantity_delta), 0)`——库存流水的**净变动**，不是条数；
 * {@code difference = stock - ledgerNetChange}；{@code matched} 就是差为 0。这里只做提示，
 * 不改库存、不写流水、不提供冲正。
 */
public record StockReconciliationView(
        long consumableId,
        long labId,
        String labName,
        String code,
        String name,
        String specification,
        String unit,
        long stock,
        long ledgerNetChange,
        long difference,
        boolean matched,
        String asOf) {

    public static StockReconciliationPageView page(List<StockReconciliationView> items, long page, long size, long total) {
        return new StockReconciliationPageView(items, page, size, total, total == 0 ? 0 : (total + size - 1) / size);
    }
}