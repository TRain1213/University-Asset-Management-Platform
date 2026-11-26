package com.labasset.returning;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 归还登记请求（契约 `DeviceReturnCreate`）：一次只登记本人一条有效借用。
 *
 * <p>损坏描述（`conditionNote`）只做记录，**不自动解除或建立维修限制**；
 * 要报修需要另建报修单（S29 起）。
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record DeviceReturnCreateRequest(
        @NotBlank(message = "借用记录不能为空")
        @Pattern(regexp = "^[1-9][0-9]{0,18}$", message = "借用记录 ID 必须是十进制正整数")
        String borrowId,

        @NotBlank(message = "损坏描述不能为空")
        @Size(min = 1, max = 500, message = "损坏描述长度需在 1—500 字之间")
        String conditionNote) {
}
