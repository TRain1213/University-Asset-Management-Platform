package com.labasset.account.entity;

import java.time.LocalDateTime;

/**
 * T01 登录会话，对应表 sys_session。
 *
 * 令牌与 CSRF 令牌只存 SHA-256 摘要（BINARY(32)），不存明文；auth_version 记录签发时的账号授权版本，
 * 账号授权变更后旧会话按版本不一致失效。expires_at 必须晚于 created_at（数据库 CHECK 约束保证）。
 */
public class SysSession {

    private Long id;
    private Long userId;
    private Long authVersion;
    private byte[] tokenHash;
    private byte[] csrfTokenHash;
    private LocalDateTime expiresAt;
    private LocalDateTime revokedAt;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getAuthVersion() {
        return authVersion;
    }

    public void setAuthVersion(Long authVersion) {
        this.authVersion = authVersion;
    }

    public byte[] getTokenHash() {
        return tokenHash;
    }

    public void setTokenHash(byte[] tokenHash) {
        this.tokenHash = tokenHash;
    }

    public byte[] getCsrfTokenHash() {
        return csrfTokenHash;
    }

    public void setCsrfTokenHash(byte[] csrfTokenHash) {
        this.csrfTokenHash = csrfTokenHash;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    public LocalDateTime getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(LocalDateTime revokedAt) {
        this.revokedAt = revokedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}