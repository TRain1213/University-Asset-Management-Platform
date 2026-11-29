package com.labasset.auth;

import com.labasset.account.entity.SysSession;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysSessionMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * 会话签发与解析。
 *
 * 有效期口径按 G0 裁定：闲置 30 分钟、绝对 8 小时。表里只有 expires_at，没有 last_seen，
 * 所以「闲置」用滑动作近似：剩余不足 5 分钟时把失效时间推到 min(now+30 分钟, 创建时间+8 小时)，
 * 每次请求最多写一次，且不会越过绝对上限。
 */
@Service
public class SessionService {

    public static final Duration IDLE_TIMEOUT = Duration.ofMinutes(30);
    public static final Duration ABSOLUTE_TIMEOUT = Duration.ofHours(8);
    private static final Duration SLIDING_THRESHOLD = Duration.ofMinutes(5);

    private final SysSessionMapper sessionMapper;
    private final SysUserMapper userMapper;
    private final String csrfSecret;

    public SessionService(SysSessionMapper sessionMapper,
                          SysUserMapper userMapper,
                          @Value("${labasset.security.csrf-secret:labasset-local-dev-csrf-secret}") String csrfSecret) {
        this.sessionMapper = sessionMapper;
        this.userMapper = userMapper;
        this.csrfSecret = csrfSecret;
    }

    /** 在调用方的事务与账号行锁内签发，auth_version 取持锁账号行的当前值。 */
    @Transactional
    public IssuedSession issue(SysUser lockedUser) {
        String token = SessionTokens.newToken();
        String csrf = SessionTokens.csrfFor(token, csrfSecret);
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SysSession session = new SysSession();
        session.setUserId(lockedUser.getId());
        session.setAuthVersion(lockedUser.getAuthVersion());
        session.setTokenHash(SessionTokens.sha256(token));
        session.setCsrfTokenHash(SessionTokens.sha256(csrf));
        session.setExpiresAt(capped(now, now.plus(IDLE_TIMEOUT)));
        sessionMapper.insert(session);
        return new IssuedSession(token, csrf, session.getId(), session.getExpiresAt());
    }

    /**
     * 解析 Cookie 令牌：撤销、过期、账号停用、认证版本不一致一律按未认证处理，对外不区分原因。
     */
    @Transactional
    public SessionContext require(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        SysSession session = sessionMapper.selectByTokenHash(SessionTokens.sha256(rawToken));
        if (session == null || session.getRevokedAt() != null) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (!session.getExpiresAt().isAfter(now)) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        SysUser user = userMapper.selectById(session.getUserId());
        if (user == null || user.getEnabled() == null || user.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        if (user.getAuthVersion() == null || !user.getAuthVersion().equals(session.getAuthVersion())) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        String csrf = SessionTokens.csrfFor(rawToken, csrfSecret);
        if (!SessionTokens.same(SessionTokens.sha256(csrf), session.getCsrfTokenHash())) {
            // 密钥轮换过，旧会话无法重算 CSRF；按失效处理而不是放行。
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        if (Duration.between(now, session.getExpiresAt()).compareTo(SLIDING_THRESHOLD) < 0) {
            LocalDateTime next = capped(session.getCreatedAt(), now.plus(IDLE_TIMEOUT));
            if (next.isAfter(session.getExpiresAt())) {
                sessionMapper.touchExpiry(session.getId(), next);
                session.setExpiresAt(next);
            }
        }
        return new SessionContext(session, user, csrf);
    }

    @Transactional
    public void revoke(SessionContext context) {
        sessionMapper.revoke(context.session().getId());
    }

    private LocalDateTime capped(LocalDateTime createdAt, LocalDateTime candidate) {
        LocalDateTime limit = createdAt.plus(ABSOLUTE_TIMEOUT);
        return candidate.isAfter(limit) ? limit : candidate;
    }
}
