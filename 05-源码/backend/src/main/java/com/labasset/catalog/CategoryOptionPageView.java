package com.labasset.catalog;

import java.util.List;

/** 分类下拉分页（只含启用项）。 */
public record CategoryOptionPageView(List<CategoryOptionView> items, int page, int size, long total,
                                     long totalPages) {

    public static CategoryOptionPageView of(List<CategoryOptionView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new CategoryOptionPageView(items, page, size, total, pages);
    }
}
