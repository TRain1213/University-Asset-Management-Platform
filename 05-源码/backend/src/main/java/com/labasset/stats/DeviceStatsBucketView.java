package com.labasset.stats;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 六桶里的一桶（S39，契约 `DeviceStatsBucket`）：件数 + 下钻参数。
 *
 * <p>`drilldownLabId`/`drilldownCategoryId` 为 null 表示该维度不限制（系统管理员看全量时就是这样），
 * 前端拼下钻链接时不能把 null 拼成空串参数。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record DeviceStatsBucketView(String displayStatus, long count, String drilldownPath,
                                    Long drilldownLabId, Long drilldownCategoryId) {
}