package com.labasset.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 新增型号（契约 `DeviceModelCreate`）：必须挂在启用中的设备类别下。 */
public record ModelCreateRequest(
        @NotBlank @Size(min = 1, max = 64) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String code,
        @NotNull @Pattern(regexp = "^[1-9][0-9]{0,18}$") String deviceCategoryId,
        @NotBlank @Size(min = 1, max = 128) String name,
        @Size(min = 1, max = 255) String specification,
        @Size(min = 1, max = 128) String manufacturer) {
}
