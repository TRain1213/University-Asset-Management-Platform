package com.labasset.consume;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.inbound.ConsumableSnapView;

/**
 * 发放明细视图（契约 `IssueItem`）：一申请恰一行，数量=申请批准量。
 *
 * <p>issuedAt 引用头部 issued_at，用于统计的半开区间。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record IssueItemView(String id,
                            String orderId,
                            String applyItemId,
                            ConsumableSnapView consumable,
                            long quantity,
                            String issuedAt) {
}