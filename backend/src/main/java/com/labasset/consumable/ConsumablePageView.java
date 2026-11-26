package com.labasset.consumable;

import java.util.List;

/** 耗材目录分页视图（S32），字段与契约 {@code ConsumablePage} 一致。 */
public record ConsumablePageView(List<ConsumableView> items, long page, long size, long total, long totalPages) {

    public static ConsumablePageView of(List<ConsumableView> items, int page, int size, long total) {
        long totalPages = size <= 0 ? 0 : (total + size - 1) / size;
        return new ConsumablePageView(items, page, size, total, totalPages);
    }
}