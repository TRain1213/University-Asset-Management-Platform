package com.labasset.stats;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 领用统计的一行（S40）：品目 + 规格 + 单位 + 区间实发量 + 区间明细条数 + 当前库存。
 *
 * <p>行是按「品目」分的，单位不同就不是同一行——本设计不做跨单位换算，也不把不同单位的数量加在一起。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ItemStatsItemView(long consumableId, String itemCode,
                                String name,
                                String specification,
                                String unit,
                                long labId,
                                String labNameSnapshot,
                                long categoryId,
                                String categoryNameSnapshot,
                                long currentStock,
                                long detailRowCount,
                                long issuedQuantity,
                                String drilldownPath) {
}