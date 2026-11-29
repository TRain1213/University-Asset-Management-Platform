package com.labasset.auth;

import com.labasset.account.entity.SysSession;
import com.labasset.account.entity.SysUser;

/**
 * 一次请求解析出的会话上下文：会话行、当前账号、以及由原始 Cookie 令牌重算出的 CSRF 令牌。
 */
public record SessionContext(SysSession session, SysUser user, String csrfToken) {
}
