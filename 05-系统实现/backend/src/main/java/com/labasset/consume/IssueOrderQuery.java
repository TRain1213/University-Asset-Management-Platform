package com.labasset.consume;

/**
 * 发放单列表查询条件。scopeApplicantId 让 USER 只看本人领用单；scopeLabId 让资产管理员只看本 lab。
 */
public record IssueOrderQuery(Long scopeApplicantId,
                              Long scopeLabId,
                              String keyword,
                              Long labId,
                              Long consumableId,
                              long offset,
                              int size) {

    public IssueOrderQuery {
        keyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
    }
}