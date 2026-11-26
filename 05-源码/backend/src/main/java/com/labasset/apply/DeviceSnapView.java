package com.labasset.apply;

import com.fasterxml.jackson.annotation.JsonInclude;

/** 申请明细里的设备快照（契约 `DeviceSnapshot`）：提交时固化，历史不随主数据改名而变。 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record DeviceSnapView(String deviceId,
                             String assetNo,
                             String deviceName,
                             String labId,
                             String labName,
                             String categoryId,
                             String categoryName,
                             String modelName,
                             String specification) {
}
