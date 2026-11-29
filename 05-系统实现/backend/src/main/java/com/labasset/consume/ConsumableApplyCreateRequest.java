package com.labasset.consume;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 提交耗材领用申请（契约 `ConsumableApplyCreate`）。
 *
 * <p>一次一种品目：数量是非负整数，单位来自品目快照；提交不预留、不扣库，也不保证审核后有库存。
 */
public record ConsumableApplyCreateRequest(
        @NotBlank
        @Pattern(regexp = "^[1-9][0-9]{0,18}$", message = "consumableId 必须是十进制ID字符串")
        String consumableId,
        @NotNull @Min(value = 1, message = "申请数量至少为 1") @Max(value = 2147483647, message = "申请数量超出上限")
        Long quantity,
        @NotBlank @Size(min = 1, max = 500) String purpose) {
}