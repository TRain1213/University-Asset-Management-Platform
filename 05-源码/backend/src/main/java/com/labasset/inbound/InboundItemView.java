package com.labasset.inbound;

/** 入库单明细（E17）：本版恰一行，数量是快照单位的整数计量值。 */
public record InboundItemView(String id,
                              String orderId,
                              ConsumableSnapView consumable,
                              long quantity) {
}