package com.labasset.lab;

import java.util.List;

/** 分页投影（契约 `LabPage`）：页码超尾返回空 items，total 只统计授权集合。 */
public record LabPageView(List<LabView> items, int page, int size, long total, long totalPages) {

    public static LabPageView of(List<LabView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new LabPageView(items, page, size, total, pages);
    }
}
