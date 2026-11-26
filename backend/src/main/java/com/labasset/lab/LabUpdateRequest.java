package com.labasset.lab;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 修改实验室（契约 `LabUpdate`）：编码不可改，所以这里没有 code。
 * 省略可空字段即清空——与 PUT 的语义一致，不做「没传就保持」的猜测。
 */
public record LabUpdateRequest(
        @NotBlank @Size(min = 1, max = 128) String name,
        @Size(min = 1, max = 200) String location,
        @Size(min = 1, max = 500) String remark,
        @Pattern(regexp = "^[1-9][0-9]{0,18}$") String responsibleUserId) {
}
