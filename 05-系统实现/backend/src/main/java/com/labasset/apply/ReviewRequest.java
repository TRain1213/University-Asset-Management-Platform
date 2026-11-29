package com.labasset.apply;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 一级审核请求（契约 `ReviewRequest`，S22）。
 *
 * <p>意见必填、去首尾空白后 1—500 字；通过即全额，不接收 approvedQuantity（设备线没有数量概念）。
 */
public record ReviewRequest(
        @NotBlank @Pattern(regexp = "APPROVED|REJECTED", message = "decision 只能是 APPROVED 或 REJECTED")
        String decision,
        @NotBlank @Size(min = 1, max = 500) String opinion) {
}
