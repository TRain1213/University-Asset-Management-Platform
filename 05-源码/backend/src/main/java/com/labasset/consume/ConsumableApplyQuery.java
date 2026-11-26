package com.labasset.consume;

/**
 * 耗材申请列表查询条件（服务层解析、Mapper 直接用）。
 *
 * <p>scopeApplicantId / scopeLabId 是鉴权范围，由服务层按角色填；其余来自 query string。
 */
public record ConsumableApplyQuery(Long scopeApplicantId,
                                   Long scopeLabId,
                                   String keyword,
                                   Long labId,
                                   String reviewStatus,
                                   String executionStatus,
                                   String progress,
                                   long offset,
                                   int size) {

    public ConsumableApplyQuery {
        keyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
    }
}