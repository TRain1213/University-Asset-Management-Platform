package com.labasset.repair;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 报修创建请求（契约 `RepairReportCreate`）。
 *
 * <p>`sourceReturnId` 可空；非空时必须是**本人、同设备**的归还记录——只在「归还时顺手报修」出现。
 */
public record RepairReportCreateRequest(
        @NotBlank(message = "设备 ID 不能为空")
        @Pattern(regexp = "^[1-9][0-9]{0,18}$", message = "设备 ID 必须是十进制正整数")
        String deviceId,

        @NotBlank(message = "故障描述不能为空")
        @Size(max = 1000, message = "故障描述最长 1000 字")
        String faultDescription,

        @Pattern(regexp = "^[1-9][0-9]{0,18}$", message = "归还记录 ID 必须是十进制正整数")
        String sourceReturnId) {
}