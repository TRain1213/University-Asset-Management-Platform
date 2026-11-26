package com.labasset.device;

/** 设备列表的筛选条件（S18，契约 `devicesList` 的 query 参数原样承载）。 */
public record DeviceQuery(String q,
                          String labId,
                          String deviceCategoryId,
                          String deviceModelId,
                          String storageLocation,
                          String displayStatus,
                          Boolean canBorrow) {
}
