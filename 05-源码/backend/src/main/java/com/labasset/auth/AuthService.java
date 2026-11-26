package com.labasset.auth;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysSessionMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.bootstrap.PasswordHasher;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 登录、注册与个人资料。
 *
 * 登录的对外失败只有一种说法（账号或密码不正确），账号不存在、已停用、口令错误都不区分——
 * 差异只进服务端日志，且不记录口令本身。
 * 签发会话在账号行锁与同一事务内完成：先锁行，再重验凭据与认证版本，最后写入会话。
 * 注册只建 USER，且不自动创建会话（注册完要显式登录）。
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final SysUserMapper userMapper;
    private final SysSessionMapper sessionMapper;
    private final SessionService sessionService;
    /** 账号不存在时也算一次哈希，避免用响应时间区分「账号不存在」与「口令错误」。 */
    private final String dummyHash;

    public AuthService(SysUserMapper userMapper, SysSessionMapper sessionMapper, SessionService sessionService) {
        this.userMapper = userMapper;
        this.sessionMapper = sessionMapper;
        this.sessionService = sessionService;
        this.dummyHash = PasswordHasher.hash("labasset-timing-equalizer".toCharArray());
    }

    @Transactional
    public LoginResult login(String username, String password) {
        SysUser user = userMapper.selectByUsernameForUpdate(username);
        char[] raw = password.toCharArray();
        try {
            if (user == null) {
                PasswordHasher.matches(raw, dummyHash);
                throw rejected();
            }
            if (user.getEnabled() == null || user.getEnabled() != 1) {
                log.warn("登录被拒：账号已停用 userId={}", user.getId());
                throw rejected();
            }
            if (!PasswordHasher.matches(raw, user.getPasswordHash())) {
                log.warn("登录被拒：凭据不匹配 userId={}", user.getId());
                throw rejected();
            }
            if (user.getAuthVersion() == null) {
                log.error("登录被拒：账号缺少认证版本 userId={}", user.getId());
                throw rejected();
            }
            IssuedSession issued = sessionService.issue(user);
            log.info("登录成功 userId={} sessionId={} authVersion={}", user.getId(), issued.sessionId(), user.getAuthVersion());
            return new LoginResult(issued, MeView.of(user, issued.csrfToken(), issued.expiresAt()));
        } finally {
            java.util.Arrays.fill(raw, '\0');
        }
    }

    /**
     * 公开注册：固定只建 USER、启用、认证版本 1；不建会话、不返回已有账号线索。
     * 重名与任何唯一键冲突都收敛成同一个 REGISTRATION_REJECTED。
     */
    @Transactional
    public RegisteredView register(String username, String password, String name, String contact) {
        SysUser user = new SysUser();
        user.setUsername(username);
        char[] raw = password.toCharArray();
        try {
            user.setPasswordHash(PasswordHasher.hash(raw));
        } finally {
            java.util.Arrays.fill(raw, '\0');
        }
        user.setDisplayName(name);
        user.setRole(Role.USER);
        user.setLabId(null);
        user.setEnabled(1);
        user.setAuthVersion(1L);
        user.setContact(contact);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException ex) {
            log.info("注册被拒：登录名已存在");
            throw new BusinessException(ErrorCode.REGISTRATION_REJECTED, "注册未通过，请更换登录名后重试");
        }
        log.info("注册成功 userId={} role=USER", user.getId());
        return new RegisteredView(String.valueOf(user.getId()), true);
    }

    /**
     * 本人资料替换：只改显示名与联系方式，角色、归属实验室、启用状态与认证版本都不动。
     * contact 省略即写 null（PUT 语义是整体替换，不是部分更新）。
     */
    @Transactional
    public SysUser updateProfile(SessionContext context, String name, String contact) {
        userMapper.updateProfile(context.user().getId(), name, contact);
        SysUser refreshed = userMapper.selectById(context.user().getId());
        log.info("资料已更新 userId={}", refreshed.getId());
        return refreshed;
    }

    /**
     * 自助改口令：锁账号行校验当前口令 → 换哈希 → auth_version +1 → 撤销该账号全部会话。
     * 版本号是「旧会话一律失效」的唯一依据：任何在版本变更前签发的会话，下一个请求都会因版本不一致被拒，
     * 所以即便有并发的旧凭据登录抢在提交前拿到了会话，提交后它同样失效。
     */
    @Transactional
    public int changePassword(SessionContext context, String currentPassword, String newPassword) {
        Long userId = context.user().getId();
        SysUser locked = userMapper.selectByIdForUpdate(userId);
        if (locked == null) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        char[] current = currentPassword.toCharArray();
        try {
            if (!PasswordHasher.matches(current, locked.getPasswordHash())) {
                log.warn("改口令被拒：当前口令不匹配 userId={}", userId);
                throw new BusinessException(ErrorCode.CREDENTIAL_CHECK_FAILED, "当前口令不正确");
            }
        } finally {
            java.util.Arrays.fill(current, '\0');
        }
        char[] next = newPassword.toCharArray();
        try {
            userMapper.updatePassword(userId, PasswordHasher.hash(next));
        } finally {
            java.util.Arrays.fill(next, '\0');
        }
        userMapper.bumpAuthVersion(userId);
        int revoked = sessionMapper.revokeAllByUser(userId);
        log.info("口令已变更 userId={} 撤销会话 {} 条", userId, revoked);
        return revoked;
    }

    private BusinessException rejected() {
        return new BusinessException(ErrorCode.INVALID_CREDENTIALS, "账号或密码不正确");
    }

    public record LoginResult(IssuedSession issued, MeView me) {
    }
}
