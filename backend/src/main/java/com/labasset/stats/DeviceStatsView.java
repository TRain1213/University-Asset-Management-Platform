package com.labasset.stats;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 设备当前状态分布（S39，契约 `DeviceStats`）。
 *
 * <p>六桶互斥：同一台设备只进一个桶，所以 `SUM(count) = total`。没有历史区间——问的是「此刻」。
 *
 * <p>每桶带 `drilldownPath` 与 `drilldownLabId`/`drilldownCategoryId`：下钻复用 `GET /api/v1/devices`
 * 的 `displayStatus`/`labId`/`deviceCategoryId` 过滤，不另开接口，也不能借下钻扩权。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record DeviceStatsView(String asOf, long total, List<DeviceStatsBucketView> buckets) {
}