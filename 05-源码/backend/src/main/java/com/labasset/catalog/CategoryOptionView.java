package com.labasset.catalog;

/** 分类下拉（契约 `CategoryOption`）：只有 id 与名称，够选就够了。 */
public record CategoryOptionView(String id, String name) {
}
