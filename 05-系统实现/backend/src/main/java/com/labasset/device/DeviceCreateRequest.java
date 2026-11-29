package com.labasset.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 新建设备（契约 `DeviceCreate`，S18）：labId 由当前资产管理员的实验室固定填，不接受请求改归属；
 * 型号必填且其类别必须处于启用；初始无借用、无维修限制。
 */
public record DeviceCreateRequest(
        @NotBlank @Size(min = 1, max = 64) String assetNo,
        @NotBlank @Size(min = 1, max = 128) String name,
        @NotBlank @Pattern(regexp = "^[1-9][0-9]{0,18}$") String deviceModelId,
        @Size(min = 1, max = 200) String storageLocation,
        @Size(min = 1, max = 500) String remark,
        String acquiredAt,
        @Size(min = 1, max = 128) String serialNo) {
}
