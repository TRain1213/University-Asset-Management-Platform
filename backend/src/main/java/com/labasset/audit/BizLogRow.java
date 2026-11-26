package com.labasset.audit;

import java.time.LocalDateTime;

/** biz_log 的查询行（脱敏投影）：只有这条日志「是谁、对什么、做了什么、什么时候」，不含前后值原文。 */
public record BizLogRow(
        long id,
        long actorId,
        String actorName,
        String action,
        String resourceType,
        Long resourceId,
        Long labId,
        LocalDateTime eventAt,
        String summary,
        String requestId) {
}
