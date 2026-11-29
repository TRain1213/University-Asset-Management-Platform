package com.labasset.apply;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 申请明细（契约 `DeviceApplyItem`）：`status` 由借用与归还事实逐件派生，不落库。 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record DeviceApplyItemView(String id,
                                  DeviceSnapView device,
                                  String status,
                                  String borrowId,
                                  String returnId) {
}
