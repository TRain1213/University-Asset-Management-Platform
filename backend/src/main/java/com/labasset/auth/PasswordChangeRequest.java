package com.labasset.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 自助改口令：必须给当前口令，新口令长度按注册口径（6—32）。
 * 不接收 userId——只能改自己的，避免多一个越权入口。
 */
public record PasswordChangeRequest(
        @NotBlank @Size(max = 128) String currentPassword,
        @NotBlank @Size(min = 6, max = 32) String newPassword) {
}
