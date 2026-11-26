package com.labasset.apply;

/** 申请列表筛选（契约 `deviceApplicationsList` 的 query 参数）。 */
public record DeviceApplyQuery(String q,
                               String labId,
                               String reviewStatus,
                               String executionStatus,
                               String progress) {
}
