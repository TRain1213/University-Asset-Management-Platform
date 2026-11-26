package com.labasset.apply;

import java.util.List;

/** 申请分页（契约 `DeviceApplyPage`）。 */
public record DeviceApplyPageView(List<DeviceApplyView> items, int page, int size, long total, long totalPages) {

    public static DeviceApplyPageView of(List<DeviceApplyView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new DeviceApplyPageView(items, page, size, total, pages);
    }
}
