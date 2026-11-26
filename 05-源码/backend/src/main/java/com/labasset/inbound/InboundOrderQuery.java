package com.labasset.inbound;

/** 入库单查询参数：q 只匹配单号，labId 仅 SYSTEM_ADMIN 可用（ASSET_ADMIN 恒本实验室）。 */
public record InboundOrderQuery(String q, String labId) {
}