package com.labasset.lab;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * 实验室启停（契约 `StatusUpdate`）。
 *
 * 停用不删历史，只是把新业务（新申请/新借出/新入库发放）挡在门外；归还与维修收尾照常。
 */
public record LabStatusRequest(@NotNull @Pattern(regexp = "^(ENABLED|DISABLED)$") String status) {
}
