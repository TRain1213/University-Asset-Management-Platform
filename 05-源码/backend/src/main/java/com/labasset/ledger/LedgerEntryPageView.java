package com.labasset.ledger;

import java.util.List;

/**
 * 台账分页信封（契约 `LedgerEntryPage`）：固定 {@code createdAt DESC, id DESC}，页码超尾返回空 items。
 */
public record LedgerEntryPageView(List<LedgerEntryView> items, long page, long size, long total, long totalPages) {
}