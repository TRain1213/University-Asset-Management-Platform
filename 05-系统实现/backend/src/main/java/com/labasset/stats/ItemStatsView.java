package com.labasset.stats;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * 按品目单位的实际领用统计（S40，契约 `ItemStats`）。
 *
 * <p>区间是半开区间 `[startAt, endAt)`；只计真实发放，不把申请、审核、发放单之外的东西当领用。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ItemStatsView(String asOf, String startAt, String endAt, List<ItemStatsItemView> rows) {
}