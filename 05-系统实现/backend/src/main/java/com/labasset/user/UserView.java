package com.labasset.user;

import com.labasset.account.entity.SysUser;

/**
 * 人员对外投影（契约 `User`）。
 *
 * 只暴露 sys_user 的展示字段：口令哈希、auth_version 与会话摘要一律不出现在响应里。
 * labId 用十进制字符串，避免前端整数精度问题。
 */
public record UserView(String id, String username, String name, String role, String labId,
                       String status, String createdAt, String updatedAt, String contact) {

    public static UserView of(SysUser user) {
        return new UserView(
                String.valueOf(user.getId()),
                user.getUsername(),
                user.getDisplayName(),
                user.getRole() == null ? null : user.getRole().name(),
                user.getLabId() == null ? null : String.valueOf(user.getLabId()),
                user.getEnabled() != null && user.getEnabled() == 1 ? "ENABLED" : "DISABLED",
                user.getCreatedAt() == null ? null : user.getCreatedAt().toString(),
                user.getUpdatedAt() == null ? null : user.getUpdatedAt().toString(),
                user.getContact());
    }
}
