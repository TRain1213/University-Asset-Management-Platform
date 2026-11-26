package com.labasset.audit;

import java.util.List;

/** 业务日志分页（BusinessLogPage）。 */
public record BusinessLogPageView(List<BusinessLogView> items, long total, int page, int size, int totalPages) {

    static BusinessLogPageView of(List<BusinessLogView> items, int page, int size, long total) {
        int pages = size <= 0 ? 0 : (int) ((total + size - 1) / size);
        return new BusinessLogPageView(items, total, page, size, pages);
    }
}
