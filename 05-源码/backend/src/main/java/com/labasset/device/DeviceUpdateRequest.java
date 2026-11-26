package com.labasset.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 编辑设备（契约 `DeviceUpdate`，S18）：只替换白名单资料。
 *
 * <p>契约要求「不允许 assetNo/labId/restrictFlag/status/borrowState 等字段」——本记录里根本没有这些键，
 * 加上全局 {@code fail-on-unknown-properties=true}，请求一旦带上就会被 422 拒掉。
 */
public record DeviceUpdateRequest(
        @NotBlank @Size(min = 1, max = 128) String name,
        @NotBlank @Pattern(regexp = "^[1-9][0-9]{0,18}$") String deviceModelId,
        @Size(min = 1, max = 200) String storageLocation,
        @Size(min = 1, max = 500) String remark,
        String acquiredAt,
        @Size(min = 1, max = 128) String serialNo) {
}
