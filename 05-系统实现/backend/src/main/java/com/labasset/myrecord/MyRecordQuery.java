package com.labasset.myrecord;

/** P29 查询条件。ownerId 不在其中：本人范围只能由会话决定，不接受客户端指定。 */
public record MyRecordQuery(String page, String size, String q, String recordType,
                            String action, String startAt, String endAt) {
}
