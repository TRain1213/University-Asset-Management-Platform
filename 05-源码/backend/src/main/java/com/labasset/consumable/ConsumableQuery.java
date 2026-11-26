package com.labasset.consumable;

/**
 * 耗材目录筛选条件（S32）。
 *
 * <p>{@code warningState} 取 {@code LOW} / {@code NORMAL}；判定口径按 R14：{@code stock < warningThreshold}
 * 才低库存，相等不预警。{@code status} 只在管理员侧生效——USER 永远只能看到启用品目，传了也不扩权。
 */
public record ConsumableQuery(
        String q,
        String labId,
        String consumableId,
        String consumableCategoryId,
        String warningState,
        String status) {
}