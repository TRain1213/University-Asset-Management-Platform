package com.labasset.auth;

import java.time.LocalDateTime;

/**
 * 新签发的会话：原始令牌只在本次响应里出现一次（写进 Cookie），服务端只留摘要。
 *
 * @param token     原始会话令牌（仅用于 Set-Cookie）
 * @param csrfToken 派生出的 CSRF 令牌（随 Me 返回给前端）
 * @param sessionId sys_session 主键
 * @param expiresAt 失效时间（UTC）
 */
public record IssuedSession(String token, String csrfToken, Long sessionId, LocalDateTime expiresAt) {
}
