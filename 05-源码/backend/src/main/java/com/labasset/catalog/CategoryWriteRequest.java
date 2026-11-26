package com.labasset.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 修改分类（契约 `DeviceCategoryWrite`）：没有 code，编码改不了。省略 remark 即清空。 */
public record CategoryWriteRequest(
        @NotBlank @Size(min = 1, max = 128) String name,
        @Size(min = 1, max = 500) String remark) {
}
