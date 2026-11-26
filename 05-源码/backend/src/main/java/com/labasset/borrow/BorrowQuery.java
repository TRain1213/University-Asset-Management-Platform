package com.labasset.borrow;

/** 借用列表的查询条件（只放契约里真的有的参数）。 */
public record BorrowQuery(Integer page, Integer size, String q, String labId, String deviceId, String state) {
}
