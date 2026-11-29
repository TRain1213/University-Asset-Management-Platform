package com.labasset.myrecord;

import java.util.List;

public record MyRecordPageView(List<MyRecordView> items, long page, long size, long total, long totalPages) {

    public static MyRecordPageView of(List<MyRecordView> items, long page, long size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new MyRecordPageView(items, page, size, total, pages);
    }
}
