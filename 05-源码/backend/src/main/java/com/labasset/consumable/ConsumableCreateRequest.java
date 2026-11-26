package com.labasset.consumable;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * 新增耗材（API-069，契约 {@code ConsumableCreate}）。
 *
 * <p>不接收 labId / stock：lab 由当前管理员会话推导，初始库存固定 0，初始数量只能走入库。
 */
public record ConsumableCreateRequest(
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 128) String name,
        @NotBlank @Size(max = 200) String specification,
        @NotBlank @Size(max = 20) String unit,
        @NotBlank @Pattern(regexp = "^[1-9][0-9]{0,18}$", message = "必须是正整数ID") String consumableCategoryId,
        @NotNull @PositiveOrZero Long warningThreshold,
        @NotBlank String status,
        @Size(max = 500) String remark) {
}