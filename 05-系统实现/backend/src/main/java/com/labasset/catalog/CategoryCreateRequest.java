package com.labasset.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 新增分类（契约 `DeviceCategoryCreate` / `ConsumableCategoryCreate`）：编码创建后不可改。 */
public record CategoryCreateRequest(
        @NotBlank @Size(min = 1, max = 32) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String code,
        @NotBlank @Size(min = 1, max = 128) String name,
        @Size(min = 1, max = 500) String remark) {
}
