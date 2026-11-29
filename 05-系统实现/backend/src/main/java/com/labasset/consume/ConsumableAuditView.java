package com.labasset.consume;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;

/**
 * 审核记录嵌入视图（契约 `ConsumableApply.audit`）。
 *
 * <p>待审时整个对象为 null（不伪造审核人与意见）；opinion 映射 audit_record.reason，
 * 审核人姓名取审核当时的快照（T03 留痕），不随账号改名。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ConsumableAuditView(String id,
                                  String decision,
                                  String opinion,
                                  PersonView reviewer,
                                  String reviewedAt) {
}