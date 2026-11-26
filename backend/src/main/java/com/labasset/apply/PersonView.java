package com.labasset.apply;

/** 人员快照（契约 `PersonSnapshot`）：只带 ID 与提交当时的显示名。 */
public record PersonView(String userId, String name) {
}
