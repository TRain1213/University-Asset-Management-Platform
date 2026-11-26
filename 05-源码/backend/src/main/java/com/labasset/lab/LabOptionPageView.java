package com.labasset.lab;

import java.util.List;

/** 选项分页（只含启用中的实验室）。 */
public record LabOptionPageView(List<LabOptionView> items, int page, int size, long total, long totalPages) {

    public static LabOptionPageView of(List<LabOptionView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new LabOptionPageView(items, page, size, total, pages);
    }
}
