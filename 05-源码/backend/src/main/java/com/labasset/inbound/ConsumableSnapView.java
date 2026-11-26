package com.labasset.inbound;

/**
 * 入库/发放明细里的品目快照（ConsumableSnapshot）。
 *
 * <p>name/specification/unit/categoryName/labName 取业务时点快照，历史不因主数据改名而变；
 * code/categoryId/consumableId 是受历史引用保护的稳定主键关系投影。
 */
public record ConsumableSnapView(String consumableId,
                                 String code,
                                 String name,
                                 String specification,
                                 String unit,
                                 String categoryId,
                                 String categoryName,
                                 String labId,
                                 String labName) {
}