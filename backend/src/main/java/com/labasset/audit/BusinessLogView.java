package com.labasset.audit;

/**
 * 受限业务日志条目（API-093 的 BusinessLog 投影）。
 *
 * 没有 before/after 字段：脱敏投影只给概要，原文留在库里供受控追溯。
 */
public record BusinessLogView(
        String id,
        LogActorView actor,
        String action,
        String resourceType,
        String resourceId,
        String labId,
        String eventAt,
        String summary,
        String requestId) {

    static BusinessLogView of(BizLogRow row, String eventAtUtc) {
        return new BusinessLogView(
                String.valueOf(row.id()),
                LogActorView.of(row),
                row.action(),
                row.resourceType(),
                row.resourceId() == null ? null : String.valueOf(row.resourceId()),
                row.labId() == null ? null : String.valueOf(row.labId()),
                eventAtUtc,
                row.summary() == null ? "" : row.summary(),
                row.requestId() == null || row.requestId().isBlank() ? "unknown" : row.requestId());
    }
}
