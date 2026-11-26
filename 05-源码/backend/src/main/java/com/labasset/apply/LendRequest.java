package com.labasset.apply;

import jakarta.validation.constraints.Size;

/**
 * 整单借出的命令备注（契约 `ActionNote`，S25）。
 *
 * <p>可以传 `{}`：借出人取当前会话、借出时间取服务器 UTC、借出件数取申请明细，
 * 一律不接收客户端伪造的办理人/时间/数量/状态。
 */
public record LendRequest(@Size(max = 500) String remark) {
}