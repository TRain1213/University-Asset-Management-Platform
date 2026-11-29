package com.labasset.repair;

/**
 * 维修记录列表参数（API-066）。`q` 匹配报修单号与设备资产编号。
 */
public record RepairRecordQuery(String q,
                                String labId,
                                String deviceId,
                                String result) {
}