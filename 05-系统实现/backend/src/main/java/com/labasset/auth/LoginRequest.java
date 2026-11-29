package com.labasset.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * LoginRequest：未知字段被拒绝（Jackson 默认忽略未知字段，故需在配置里开启 fail-on-unknown-properties），
 * 用户名与口令长度/格式与契约一致。
 */
public record LoginRequest(
        @NotBlank
        @Size(min = 3, max = 64)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_.-]{2,63}$")
        String username,

        @NotBlank
        @Size(min = 1, max = 128)
        String password) {
}
