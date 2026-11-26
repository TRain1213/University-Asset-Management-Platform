package com.labasset.consume;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;
import java.util.List;

/**
 * 耗材领用申请视图（契约 `ConsumableApply`）。
 *
 * <p>reviewStatus 映射 consumable_apply.status；executionStatus 由唯一发放单事实派生（不落库第二套状态）；
 * progress 只读派生。ISSUED 才 issuedAt/issueOrderId 非 null，其余保持 null 而不是省略键。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ConsumableApplyView(String id,
                                  String applyNo,
                                  String labId,
                                  String labNameSnapshot,
                                  PersonView applicant,
                                  String purpose,
                                  String reviewStatus,
                                  String executionStatus,
                                  String progress,
                                  List<ConsumableApplyItemView> items,
                                  ConsumableAuditView audit,
                                  String submittedAt,
                                  String issuedAt,
                                  String issueOrderId) {
}