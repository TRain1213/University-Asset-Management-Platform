package com.labasset.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 新增人员（契约 `UserCreate`）：角色必填，实验室按角色规则校验（见 UserService）。
 * 口令不裁剪、不记录、不回显。
 */
public record UserCreateRequest(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_.-]{2,63}$") String username,
        @NotBlank @Size(min = 6, max = 32) String password,
        @NotBlank @Size(max = 64) String name,
        @NotNull @Pattern(regexp = "^(USER|ASSET_ADMIN|SYSTEM_ADMIN)$") String role,
        @Pattern(regexp = "^[1-9][0-9]{0,18}$") String labId,
        @Size(max = 128) String contact) {
}
