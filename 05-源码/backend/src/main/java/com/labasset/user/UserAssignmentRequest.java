package com.labasset.user;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** 角色与实验室原子分配（契约 `UserAssignment`）：labId 可为 null，规则见 UserService。 */
public record UserAssignmentRequest(
        @NotNull @Pattern(regexp = "^(USER|ASSET_ADMIN|SYSTEM_ADMIN)$") String role,
        @Pattern(regexp = "^[1-9][0-9]{0,18}$") String labId) {
}
