package com.labasset.repair;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 开始维修处理（契约 `RepairProcessRequest`）。REPORTED → PROCESSING，维修限制不变。
 */
public record RepairProgressRequest(
        @NotBlank(message = "处理备注不能为空")
        @Size(max = 500, message = "处理备注最长 500 字")
        String remark) {
}