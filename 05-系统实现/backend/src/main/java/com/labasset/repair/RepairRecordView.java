package com.labasset.repair;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;

/**
 * 维修最终记录投影（契约 `RepairRecord`，S30 才会真正产生）。
 *
 * <p>`cost` 用十进制字符串下发（契约要求 decimal(12,2) 字符串，不收 JSON 浮点数）。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record RepairRecordView(
        String id,
        String reportId,
        String reportNo,
        String deviceId,
        String assetNo,
        String deviceName,
        String labId,
        String faultDescription,
        String repairerName,
        String result,
        String resultDescription,
        String cost,
        String restrictionAfter,
        PersonView recorder,
        String completedAt) {
}