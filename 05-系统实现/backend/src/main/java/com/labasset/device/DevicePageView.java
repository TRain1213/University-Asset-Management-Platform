package com.labasset.device;

import java.util.List;

/** 分页投影（契约 `DevicePage`）：total 只统计授权集合，页码超尾返回空 items。 */
public record DevicePageView(List<DeviceView> items, int page, int size, long total, long totalPages) {

    public static DevicePageView of(List<DeviceView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new DevicePageView(items, page, size, total, pages);
    }
}
