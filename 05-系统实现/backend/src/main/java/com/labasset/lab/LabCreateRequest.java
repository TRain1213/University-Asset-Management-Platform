package com.labasset.lab;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 新增实验室（契约 `LabCreate`）：code 由字母数字下划线连字符组成，创建后不可改。
 * responsibleUserId 允许空；给了就必须是存在的账号。
 */
public record LabCreateRequest(
        @NotBlank @Size(min = 1, max = 32) @Pattern(regexp = "^[A-Za-z0-9_-]+$") String code,
        @NotBlank @Size(min = 1, max = 128) String name,
        @Size(min = 1, max = 200) String location,
        @Size(min = 1, max = 500) String remark,
        @Pattern(regexp = "^[1-9][0-9]{0,18}$") String responsibleUserId) {
}
