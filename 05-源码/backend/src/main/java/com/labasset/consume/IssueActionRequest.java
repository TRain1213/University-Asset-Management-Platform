package com.labasset.consume;

import jakarta.validation.constraints.Size;

/**
 * 发放动作请求（契约 `ActionNote`）：本版只接受可选备注，不接收数量、单位或实验室。
 *
 * <p>数量恒为申请单的全额批准量；实验室由管理员固定，都不允许客户端改。
 */
public record IssueActionRequest(@Size(max = 500) String remark) {
}