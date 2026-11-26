package com.labasset.auth;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.account.entity.SysUser;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Me 响应数据，字段与契约 components.schemas.Me 一一对应。
 * id/labId 用十进制字符串，避免浏览器整数精度丢失；labId 与 contact 允许为 null（字段本身必须出现）。
 * csrfToken 不写日志、不落库明文；sessionExpiresAt 输出为 UTC Z。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record MeView(
        String id,
        String username,
        String name,
        String role,
        String labId,
        String status,
        String csrfToken,
        String sessionExpiresAt,
        String contact) {

    public static MeView of(SysUser user, String csrfToken, LocalDateTime expiresAt) {
        return new MeView(
                String.valueOf(user.getId()),
                user.getUsername(),
                user.getDisplayName(),
                user.getRole() == null ? null : user.getRole().name(),
                user.getLabId() == null ? null : String.valueOf(user.getLabId()),
                user.getEnabled() != null && user.getEnabled() == 1 ? "ENABLED" : "DISABLED",
                csrfToken,
                expiresAt.toInstant(ZoneOffset.UTC).toString(),
                user.getContact());
    }
}
