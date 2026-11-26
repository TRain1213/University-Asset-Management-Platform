package com.labasset.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * RegisterRequest：只接受普通使用人员的注册字段。
 * role/status/labId 不在白名单内——请求体带这些字段会因 additionalProperties: false 被拒（400），
 * 而不是「忽略后默默按 USER 处理」。contact 可空，省略即不写。
 */
public record RegisterRequest(
        @NotBlank
        @Size(min = 3, max = 64)
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9_.-]{2,63}$")
        String username,

        @NotBlank
        @Size(min = 6, max = 32)
        String password,

        @NotBlank
        @Size(min = 1, max = 64)
        String name,

        @Size(min = 1, max = 128)
        String contact) {
}
