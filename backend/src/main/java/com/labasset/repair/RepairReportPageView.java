package com.labasset.repair;

import java.util.List;

/**
 * 报修单分页信封（契约 `RepairReportPage`）。
 */
public record RepairReportPageView(List<RepairReportView> items,
                                   int page,
                                   int size,
                                   long total,
                                   int totalPages) {

    public static RepairReportPageView of(List<RepairReportView> items, int page, int size, long total) {
        int totalPages = size <= 0 ? 0 : (int) ((total + size - 1) / size);
        return new RepairReportPageView(items, page, size, total, totalPages);
    }
}