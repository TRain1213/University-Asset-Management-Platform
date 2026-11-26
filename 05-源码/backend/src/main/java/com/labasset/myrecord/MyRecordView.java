package com.labasset.myrecord;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** 契约 `MyRecord`：本人事件投影。可空字段显式输出 null，前端才能区分「没有」与「没给」。 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record MyRecordView(String eventId,
                           String recordType,
                           String resourceId,
                           String documentNo,
                           String sourceLabelSnapshot,
                           String labId,
                           String action,
                           String displayState,
                           PersonView operatorSnapshot,
                           String eventAt,
                           String summary,
                           List<FieldChange> beforeAfter,
                           String detailPath) {

    public record PersonView(String userId, String name) {
    }
}
