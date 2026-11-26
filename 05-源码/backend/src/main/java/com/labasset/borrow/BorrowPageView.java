package com.labasset.borrow;

import java.util.List;

/** 借用分页（契约 `BorrowPage`）。 */
public record BorrowPageView(List<BorrowView> items, int page, int size, long total, long totalPages) {

    public static BorrowPageView of(List<BorrowView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new BorrowPageView(items, page, size, total, pages);
    }
}
