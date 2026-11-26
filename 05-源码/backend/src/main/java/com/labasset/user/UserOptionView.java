package com.labasset.user;

/** 责任人选项（契约 `userOptions`）：只给 id 与名字，够下拉框用。 */
public record UserOptionView(String id, String name, String username, String labId) {
}
