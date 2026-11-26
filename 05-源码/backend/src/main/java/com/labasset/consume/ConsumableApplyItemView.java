package com.labasset.consume;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.inbound.ConsumableSnapView;

/**
 * 耗材申请明细（契约 `ConsumableApplyItem`）。
 *
 * <p>一次一种品目，所以明细恒为一行；approvedQuantity 待审/驳回为 null，通过时等于申请量。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ConsumableApplyItemView(String id,
                                      ConsumableSnapView consumable,
                                      long appliedQuantity,
                                      Long approvedQuantity) {
}