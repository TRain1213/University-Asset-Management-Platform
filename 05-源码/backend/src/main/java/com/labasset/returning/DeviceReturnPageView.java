package com.labasset.returning;

import java.util.List;

/** 归还记录分页（契约 `DeviceReturnPage`）。 */
public record DeviceReturnPageView(List<DeviceReturnView> items, int page, int size, long total, int totalPages) {

    public static DeviceReturnPageView of(List<DeviceReturnView> items, int page, int size, long total) {
        int pages = size <= 0 ? 0 : (int) ((total + size - 1) / size);
        return new DeviceReturnPageView(items, page, size, total, pages);
    }
}
