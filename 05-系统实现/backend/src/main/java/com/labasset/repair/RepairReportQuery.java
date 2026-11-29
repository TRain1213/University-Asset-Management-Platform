package com.labasset.repair;

/**
 * 报修单列表参数（API-061）。`q` 只匹配报修单号与设备资产编号，其余是精确匹配。
 */
public record RepairReportQuery(String q,
                                String labId,
                                String status,
                                String deviceId,
                                String unfinished) {
}