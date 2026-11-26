package com.labasset.ledger;

/**
 * 台账列表的原始查询参数（S37）：本步只做契约里列出的筛选，不自造范围参数。
 */
public record LedgerQuery(String q, String labId, String assetType, String categoryId) {
}