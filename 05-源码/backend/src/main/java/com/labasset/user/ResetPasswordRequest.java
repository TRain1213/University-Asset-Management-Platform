package com.labasset.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 管理员重置口令（契约 `ResetPassword`）：只收新口令，成功只回 ack。 */
public record ResetPasswordRequest(@NotBlank @Size(min = 6, max = 32) String newPassword) {
}
