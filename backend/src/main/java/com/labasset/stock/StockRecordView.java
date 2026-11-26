package com.labasset.stock;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;
import com.labasset.inbound.ConsumableSnapView;

/**
 * 库存流水（E20）。
 *
 * <p>来源只有一条：入库明细 XOR 发放明细，所以 inboundItemId / issueItemId 必有一个为 null 且键必在；
 * quantityDelta 入库为正、发放为负，恒有 stockAfter = stockBefore + quantityDelta。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record StockRecordView(String id,
                              String labId,
                              ConsumableSnapView consumable,
                              String direction,
                              long quantityDelta,
                              long stockBefore,
                              long stockAfter,
                              String inboundItemId,
                              String issueItemId,
                              PersonView operator,
                              String eventAt) {
}