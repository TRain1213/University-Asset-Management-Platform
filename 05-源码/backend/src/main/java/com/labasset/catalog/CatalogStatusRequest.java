package com.labasset.catalog;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 分类/型号启停：目标状态与现状一致按成功返回，不重复留痕。 */
public record CatalogStatusRequest(@NotNull @Pattern(regexp = "^(ENABLED|DISABLED)$") String status) {
}
