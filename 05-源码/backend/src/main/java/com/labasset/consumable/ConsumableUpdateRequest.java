package com.labasset.consumable;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * 修改耗材资料（API-071，契约 {@code ConsumableUpdate}）。
 *
 * <p>不接收 code / labId / stock。单位：有任一申请明细或出入库事实即锁死（409 {@code UNIT_HISTORY_LOCKED}）；
 * 规格与类别：有申请/入库/发放引用即冻结（409 {@code IMMUTABLE_HISTORY}）。换单位另建品目，不做换算。
 */
public record ConsumableUpdateRequest(
        @NotBlank @Size(max = 128) String name,
        @NotBlank @Size(max = 200) String specification,
        @NotBlank @Size(max = 20) String unit,
        @NotBlank @Pattern(regexp = "^[1-9][0-9]{0,18}$", message = "必须是正整数ID") String consumableCategoryId,
        @NotNull @PositiveOrZero Long warningThreshold,
        @NotBlank String status,
        @Size(max = 500) String remark) {
}