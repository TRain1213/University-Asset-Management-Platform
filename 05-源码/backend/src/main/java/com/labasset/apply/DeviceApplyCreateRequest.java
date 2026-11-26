package com.labasset.apply;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 提交设备申请（契约 `DeviceApplyCreate`，S21）。
 *
 * <p>`deviceIds` 是十进制 ID 字符串数组：非空、互不重复、都可转为 BIGINT；
 * 「同一台设备只出现一次」用契约里的 `uniqueItems` 语义，重复时按 422 拒，不做静默去重。
 */
public record DeviceApplyCreateRequest(
        @NotEmpty @Size(min = 1, max = 100) List<@NotBlank @Pattern(regexp = "^[1-9][0-9]{0,18}$") String> deviceIds,
        @NotBlank @Size(min = 1, max = 500) String purpose,
        @NotBlank String expectedReturnAt) {
}
