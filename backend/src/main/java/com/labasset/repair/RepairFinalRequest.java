package com.labasset.repair;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 维修最终结果（契约 `RepairFinalRequest`）。
 *
 * <p>`cost` 是 decimal(12,2) 的**十进制字符串**（非负、两位小数），不收 JSON 浮点数；
 * 契约里没有 `releaseRestriction` 之类的开关——限制解除只看 `result`。
 */
public record RepairFinalRequest(
        @NotBlank(message = "维修人不能为空")
        @Size(max = 128, message = "维修人最长 128 字")
        String repairerName,

        @NotBlank(message = "维修结果不能为空")
        @Pattern(regexp = "^(REPAIRED|UNREPAIRED)$", message = "维修结果只能是 REPAIRED 或 UNREPAIRED")
        String result,

        @NotBlank(message = "结果说明不能为空")
        @Size(max = 1000, message = "结果说明最长 1000 字")
        String resultDescription,

        @NotBlank(message = "费用不能为空")
        @Pattern(regexp = "^(0|[1-9][0-9]{0,9})\\.[0-9]{2}$", message = "费用必须是非负的两位小数，例如 0.00")
        String cost) {
}