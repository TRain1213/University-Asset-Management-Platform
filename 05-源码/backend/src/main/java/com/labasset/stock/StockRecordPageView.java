package com.labasset.stock;

import java.util.List;

/** 库存流水分页。 */
public record StockRecordPageView(List<StockRecordView> items,
                                  int page,
                                  int size,
                                  long total,
                                  long totalPages) {

    public static StockRecordPageView of(List<StockRecordView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new StockRecordPageView(items, page, size, total, pages);
    }
}