package com.labasset.returning;

/** 归还列表筛选（对应 API-057 的查询参数，scope* 由服务端按角色填）。 */
public record DeviceReturnQuery(String q, Long labId, String status, Long scopeApplicantId, Long scopeLabId) {
}
