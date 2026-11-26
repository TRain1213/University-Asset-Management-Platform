package com.labasset.consumable;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 耗材目录条目的对外视图（S32）。
 *
 * <p>{@code status} 是契约 {@code ConsumableCreate/ConsumableUpdate} 要求显式提交的字段，
 * 但 {@code Consumable} 视图本身没列它；P18 的编辑框需要回填，所以这里补出来（同 S21 给
 * {@code DeviceApply} 补 {@code pendingConfirm} 的处理），不改落库字段名。
 *
 * <p>{@code remark} 用 ALWAYS 保住 null——全局序列化是 {@code non_null}，不加注解这个键会被吞掉。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ConsumableView(
        String id,
        String code,
        String name,
        String specification,
        String unit,
        String labId,
        String labName,
        String consumableCategoryId,
        String categoryName,
        long stock,
        long warningThreshold,
        String warningState,
        String status,
        boolean unitLocked,
        String remark,
        String createdAt,
        String updatedAt) {
}