package com.labasset.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * ProfileUpdate：PUT 式替换本人可改资料。
 * 只有 name 必填、contact 可选（省略即清空）；username/role/labId/status 不在白名单，带进来直接 400。
 */
public record ProfileUpdateRequest(
        @NotBlank
        @Size(min = 1, max = 64)
        String name,

        @Size(min = 1, max = 128)
        String contact) {
}
