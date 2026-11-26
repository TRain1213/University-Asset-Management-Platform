package com.labasset.consume;

import java.util.List;

/** 耗材申请分页（契约 `ConsumableApplyPage`）：固定 createdAt DESC, id DESC，页码超尾返回空 items。 */
public record ConsumableApplyPageView(List<ConsumableApplyView> items,
                                      long page,
                                      long size,
                                      long total,
                                      long totalPages) {

    public static ConsumableApplyPageView of(List<ConsumableApplyView> items, long page, long size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new ConsumableApplyPageView(items, page, size, total, pages);
    }
}