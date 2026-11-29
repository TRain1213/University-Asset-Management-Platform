package com.labasset.repair;

import java.util.List;

/**
 * 维修记录分页信封（契约 `RepairRecordPage`）。
 */
public record RepairRecordPageView(List<RepairRecordView> items,
                                   int page,
                                   int size,
                                   long total,
                                   int totalPages) {

    public static RepairRecordPageView of(List<RepairRecordView> items, int page, int size, long total) {
        int totalPages = size <= 0 ? 0 : (int) ((total + size - 1) / size);
        return new RepairRecordPageView(items, page, size, total, totalPages);
    }
}