package com.labasset.catalog;

import java.util.List;

/** 型号下拉分页。 */
public record ModelOptionPageView(List<ModelOptionView> items, int page, int size, long total, long totalPages) {

    public static ModelOptionPageView of(List<ModelOptionView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new ModelOptionPageView(items, page, size, total, pages);
    }
}
