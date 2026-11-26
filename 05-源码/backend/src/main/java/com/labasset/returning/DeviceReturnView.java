package com.labasset.returning;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;

/**
 * 归还记录（契约 `DeviceReturn`）。
 *
 * <p>`confirmer` 与 `confirmedAt` 在 PENDING 时必须是显式 null（不是缺键），
 * 所以这里用 {@code ALWAYS}：全局 `non_null` 会把 null 字段整段吞掉。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record DeviceReturnView(
        String id,
        String borrowId,
        String deviceId,
        String labId,
        String applyId,
        String applyNo,
        String assetNo,
        String deviceName,
        PersonView registrant,
        String conditionNote,
        String status,
        String registeredAt,
        PersonView confirmer,
        String confirmedAt) {
}
