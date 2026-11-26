package com.labasset.catalog;

import java.util.List;

/** 型号分页（契约 `DeviceModelPage`）。 */
public record ModelPageView(List<ModelView> items, int page, int size, long total, long totalPages) {

    public static ModelPageView of(List<ModelView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new ModelPageView(items, page, size, total, pages);
    }
}
