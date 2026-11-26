package com.labasset.catalog;

/** 型号下拉（契约 `ModelOption`）：只由所属类别启用的型号进入。 */
public record ModelOptionView(String id, String name, String deviceCategoryId) {
}
