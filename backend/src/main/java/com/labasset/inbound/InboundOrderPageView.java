package com.labasset.inbound;

import java.util.List;

/** 入库单分页：先鉴权过滤后 COUNT，页码超尾返回空 items。 */
public record InboundOrderPageView(List<InboundOrderView> items,
                                   int page,
                                   int size,
                                   long total,
                                   long totalPages) {

    public static InboundOrderPageView of(List<InboundOrderView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new InboundOrderPageView(items, page, size, total, pages);
    }
}