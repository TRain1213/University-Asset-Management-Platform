package com.labasset.lab;

/** 实验室下拉选项（契约 `labOptions`）：只给 id/编码/名称，够选就够了。 */
public record LabOptionView(String id, String code, String name) {
}
