package com.labasset.stock;

/** 库存流水查询参数：时间区间必须成对（左闭右开），q 只匹配快照物料编号/名称。 */
public record StockRecordQuery(String q,
                               String labId,
                               String consumableId,
                               String direction,
                               String startAt,
                               String endAt) {
}