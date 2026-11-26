package com.labasset.returning;

import jakarta.validation.constraints.Size;

/**
 * 归还确认的命令备注（契约 `ActionNote`，S27）。
 *
 * <p>可以传 `{}`：确认人取当前会话、确认时间取服务器 UTC，一律不接收客户端伪造的
 * 办理人/时间/状态。`remark` 落到 `device_return.confirmation_note`。
 */
public record ConfirmActionRequest(@Size(max = 500, message = "确认备注最长 500 字") String remark) {
}
