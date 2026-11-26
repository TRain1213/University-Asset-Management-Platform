package com.labasset.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 启停（契约 `StatusUpdate`）：同一目标状态重复提交按成功处理，不重复留痕。 */
public record StatusRequest(@NotNull @Pattern(regexp = "^(ENABLED|DISABLED)$") String status) {
}
