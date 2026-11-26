package com.labasset.apply;

/** 审核结果投影（契约 `DeviceApply.audit`）：未审核时整块为 null，不用空对象占位。 */
public record AuditView(String id, String decision, String opinion, PersonView reviewer, String reviewedAt) {
}
