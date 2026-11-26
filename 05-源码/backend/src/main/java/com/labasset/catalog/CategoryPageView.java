package com.labasset.catalog;

import java.util.List;

/** 分类分页（契约 `DeviceCategoryPage` / `ConsumableCategoryPage`）。 */
public record CategoryPageView(List<CategoryView> items, int page, int size, long total, long totalPages) {

    public static CategoryPageView of(List<CategoryView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new CategoryPageView(items, page, size, total, pages);
    }
}
