package com.labasset.stock;

import java.util.List;

/** 核对分页信封（契约 `StockReconciliationPage`）。 */
public record StockReconciliationPageView(List<StockReconciliationView> items,
                                          long page,
                                          long size,
                                          long total,
                                          long totalPages) {
}