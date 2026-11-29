package com.labasset.user;

import java.util.List;

/** 分页投影（契约 `UserPage`）：页码超尾返回空 items，total 只统计授权集合。 */
public record UserPageView(List<UserView> items, int page, int size, long total, long totalPages) {

    public static UserPageView of(List<UserView> items, int page, int size, long total) {
        long pages = size <= 0 ? 0 : (total + size - 1) / size;
        return new UserPageView(items, page, size, total, pages);
    }
}
