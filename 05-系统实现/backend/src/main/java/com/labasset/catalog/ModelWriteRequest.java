package com.labasset.catalog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** 修改型号（契约 `DeviceModelWrite`）：可换类别；省略可空字段即清空。 */
public record ModelWriteRequest(
        @NotNull @Pattern(regexp = "^[1-9][0-9]{0,18}$") String deviceCategoryId,
        @NotBlank @Size(min = 1, max = 128) String name,
        @Size(min = 1, max = 255) String specification,
        @Size(min = 1, max = 128) String manufacturer) {
}
