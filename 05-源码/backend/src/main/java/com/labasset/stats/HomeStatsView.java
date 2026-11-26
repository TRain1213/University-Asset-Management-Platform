package com.labasset.stats;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 首页汇总（S40，契约 `HomeStats`）。
 *
 * <p>`scope` 说明这几个数覆盖到哪：USER 是「公开设备目录 + 本人待审」，ASSET_ADMIN 是「本 lab」，
 * SYSTEM_ADMIN 是「全量」。`warningItemCount` 是<strong>预警品目条数</strong>，不是数量合计——
 * 不同单位不能相加，所以首页只报条数。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record HomeStatsView(String asOf,
                            long deviceCount,
                            long warningItemCount,
                            long myPendingDeviceApplications,
                            long myPendingConsumableApplications,
                            String scope) {
}