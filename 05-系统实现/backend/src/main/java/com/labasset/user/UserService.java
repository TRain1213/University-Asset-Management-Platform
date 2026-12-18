package com.labasset.user;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysSessionMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.audit.AuditLog;
import com.labasset.auth.AccessScope;
import com.labasset.bootstrap.PasswordHasher;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import static com.labasset.common.Strings.blankToNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 人员管理（S14）。
 *
 * 三条硬规则：
 * 1. ASSET_ADMIN 必须挂一个启用中的实验室；SYSTEM_ADMIN 的 labId 必须为空（数据库 ck_user_lab_role 也这么约束）。
 * 2. 最后一名「启用中的系统管理员」不能被停用、降级或删除——否则系统再也没人能管人。
 * 3. 角色/实验室变更、停用、重置口令都要撤销该账号全部会话（与 S12 的版本号机制一致）。
 *
 * 删除只对没有业务引用的人生效：有引用时数据库外键会拒绝，这里翻译成「请改用停用」。
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private static final int MAX_PAGE_SIZE = 100;

    private final SysUserMapper userMapper;
    private final SysSessionMapper sessionMapper;
    private final SysLabMapper labMapper;
    private final AuditLog audit;

    public UserService(SysUserMapper userMapper, SysSessionMapper sessionMapper, SysLabMapper labMapper,
                       AuditLog audit) {
        this.userMapper = userMapper;
        this.sessionMapper = sessionMapper;
        this.labMapper = labMapper;
        this.audit = audit;
    }

    public UserPageView list(AccessScope scope, String q, String role, String status, String labId,
                             int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Long labFilter = scope.isSystemAdmin() ? parseId(labId) : scope.labId();
        Integer enabled = status == null ? null : ("ENABLED".equals(status) ? 1 : 0);
        String roleFilter = role == null || role.isBlank() ? null : role;
        long total = userMapper.countSearch(blankToNull(q), roleFilter, enabled, labFilter);
        List<SysUser> rows = userMapper.search(blankToNull(q), roleFilter, enabled, labFilter,
                (safePage - 1) * safeSize, safeSize);
        List<UserView> items = new ArrayList<>(rows.size());
        for (SysUser row : rows) {
            items.add(UserView.of(row));
        }
        return UserPageView.of(items, safePage, safeSize, total);
    }

    /** 责任人选项：管理员（系统/资产）可按需指定 labId 查看全校启用人员。 */
    public UserPageView options(AccessScope scope, String q, String labId, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Long labFilter = scope.isAdmin() ? parseId(labId) : scope.labId();
        long total = userMapper.countSearch(blankToNull(q), null, 1, labFilter);
        List<SysUser> rows = userMapper.search(blankToNull(q), null, 1, labFilter,
                (safePage - 1) * safeSize, safeSize);
        List<UserView> items = new ArrayList<>(rows.size());
        for (SysUser row : rows) {
            items.add(UserView.of(row));
        }
        return UserPageView.of(items, safePage, safeSize, total);
    }

    public UserView get(long userId) {
        return UserView.of(requireUser(userId));
    }

    @Transactional
    public UserView create(UserCreateRequest request, AccessScope actor, String requestId) {
        Role role = Role.valueOf(request.role());
        Long labId = resolveLabId(role, request.labId());
        SysUser user = new SysUser();
        user.setUsername(request.username());
        char[] raw = request.password().toCharArray();
        try {
            user.setPasswordHash(PasswordHasher.hash(raw));
        } finally {
            java.util.Arrays.fill(raw, '\0');
        }
        user.setDisplayName(request.name());
        user.setRole(role);
        user.setLabId(labId);
        user.setEnabled(1);
        user.setAuthVersion(1L);
        user.setContact(request.contact());
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException duplicate) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "登录名已存在");
        }
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("username", user.getUsername());
        after.put("role", role.name());
        after.put("labId", labId == null ? null : String.valueOf(labId));
        after.put("status", "ENABLED");
        audit.record(actor, requestId, "USER_CREATED", "USER", user.getId(), label(user), labId,
                "新增人员 " + label(user) + "（" + role.name() + "）", Map.of(), after);
        log.info("新增人员 userId={} role={} labId={}", user.getId(), role, labId);
        return UserView.of(userMapper.selectById(user.getId()));
    }

    @Transactional
    public UserView update(long userId, UserUpdateRequest request) {
        requireUser(userId);
        userMapper.updateProfile(userId, request.name(), request.contact());
        return UserView.of(userMapper.selectById(userId));
    }

    /** 角色与实验室一起换；换掉本身就会让旧会话失效（角色变了，权限也变了）。 */
    @Transactional
    public UserView assign(long userId, UserAssignmentRequest request, AccessScope actor, String requestId) {
        SysUser current = requireUserForUpdate(userId);
        Role role = Role.valueOf(request.role());
        Long labId = resolveLabId(role, request.labId());
        boolean wasEnabledAdmin = current.getRole() == Role.SYSTEM_ADMIN && isEnabled(current);
        boolean staysEnabledAdmin = role == Role.SYSTEM_ADMIN && isEnabled(current);
        if (wasEnabledAdmin && !staysEnabledAdmin) {
            requireNotLastAdmin();
        }
        userMapper.updateAssignment(userId, role.name(), labId);
        if (current.getRole() != role || !Objects.equals(current.getLabId(), labId)) {
            userMapper.bumpAuthVersion(userId);
            int revoked = sessionMapper.revokeAllByUser(userId);
            Map<String, Object> before = new LinkedHashMap<>();
            before.put("role", current.getRole().name());
            before.put("labId", current.getLabId() == null ? null : String.valueOf(current.getLabId()));
            Map<String, Object> after = new LinkedHashMap<>();
            after.put("role", role.name());
            after.put("labId", labId == null ? null : String.valueOf(labId));
            audit.record(actor, requestId, "USER_ASSIGNMENT_CHANGED", "USER", userId, label(current), labId,
                    "变更权限 " + label(current) + "：" + current.getRole().name() + " → " + role.name(), before, after);
            log.info("角色变更撤销会话 userId={} revoked={} role={} labId={}", userId, revoked, role, labId);
        }
        return UserView.of(userMapper.selectById(userId));
    }

    @Transactional
    public UserView setStatus(long userId, String status, AccessScope actor, String requestId) {
        SysUser current = requireUserForUpdate(userId);
        boolean targetEnabled = "ENABLED".equals(status);
        boolean currentlyEnabled = isEnabled(current);
        if (currentlyEnabled == targetEnabled) {
            return UserView.of(current);
        }
        if (!targetEnabled && current.getRole() == Role.SYSTEM_ADMIN) {
            requireNotLastAdmin();
        }
        userMapper.updateEnabled(userId, targetEnabled ? 1 : 0);
        if (!targetEnabled) {
            userMapper.bumpAuthVersion(userId);
            sessionMapper.revokeAllByUser(userId);
            log.info("停用人员撤销会话 userId={}", userId);
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", currentlyEnabled ? "ENABLED" : "DISABLED");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", targetEnabled ? "ENABLED" : "DISABLED");
        audit.record(actor, requestId, "USER_STATUS_CHANGED", "USER", userId, label(current), current.getLabId(),
                (targetEnabled ? "启用人员 " : "停用人员 ") + label(current), before, after);
        return UserView.of(userMapper.selectById(userId));
    }

    /** 删除只对无业务引用者生效；最后一名系统管理员同样不允许删。 */
    @Transactional
    public void delete(long userId, AccessScope actor, String requestId) {
        SysUser current = requireUserForUpdate(userId);
        if (current.getRole() == Role.SYSTEM_ADMIN && isEnabled(current)) {
            requireNotLastAdmin();
        }
        sessionMapper.revokeAllByUser(userId);
        try {
            userMapper.deleteById(userId);
        } catch (DataIntegrityViolationException referenced) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS, "该人员已有业务引用，不能删除，请改用停用");
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("username", current.getUsername());
        before.put("role", current.getRole().name());
        before.put("labId", current.getLabId() == null ? null : String.valueOf(current.getLabId()));
        before.put("status", isEnabled(current) ? "ENABLED" : "DISABLED");
        audit.record(actor, requestId, "USER_DELETED", "USER", userId, label(current), current.getLabId(),
                "删除人员 " + label(current), before, Map.of());
        log.info("删除人员 userId={}", userId);
    }

    @Transactional
    public void resetPassword(long userId, String newPassword) {
        requireUser(userId);
        char[] raw = newPassword.toCharArray();
        try {
            userMapper.updatePassword(userId, PasswordHasher.hash(raw));
        } finally {
            java.util.Arrays.fill(raw, '\0');
        }
        userMapper.bumpAuthVersion(userId);
        int revoked = sessionMapper.revokeAllByUser(userId);
        log.info("管理员重置口令 userId={} 撤销会话 {} 条", userId, revoked);
    }

    private String label(SysUser user) {
        String name = user.getDisplayName() == null || user.getDisplayName().isBlank()
                ? user.getUsername() : user.getDisplayName();
        return name + "（" + user.getUsername() + "）";
    }

    private void requireNotLastAdmin() {
        if (userMapper.lockEnabledIdsByRole(Role.SYSTEM_ADMIN.name()).size() <= 1) {
            throw new BusinessException(ErrorCode.LAST_SYSTEM_ADMIN, "至少要保留一名启用中的系统管理员");
        }
    }

    private boolean isEnabled(SysUser user) {
        return user.getEnabled() != null && user.getEnabled() == 1;
    }

    private SysUser requireUser(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "人员不存在");
        }
        return user;
    }

    private SysUser requireUserForUpdate(long userId) {
        SysUser user = userMapper.selectByIdForUpdate(userId);
        if (user == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "人员不存在");
        }
        return user;
    }

    /**
     * 角色与实验室的组合规则：SYSTEM_ADMIN 必须空、ASSET_ADMIN 必须指向启用中的实验室、
     * USER 可空也可挂（只作人员归属，不给他读别人的范围）。
     */
    private Long resolveLabId(Role role, String labId) {
        if (labId == null || labId.isBlank()) {
            if (role == Role.ASSET_ADMIN) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "资产管理员必须归属一个实验室");
            }
            return null;
        }
        if (role == Role.SYSTEM_ADMIN) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "系统管理员不能归属实验室");
        }
        Long id = parseId(labId);
        SysLab lab = labMapper.selectById(id);
        if (lab == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "实验室不存在");
        }
        if (role == Role.ASSET_ADMIN && (lab.getEnabled() == null || lab.getEnabled() != 1)) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "该实验室已停用，不能分配给资产管理员");
        }
        return id;
    }

    private Long parseId(String raw) {
        return Ids.optionalDigitId(raw);
    }
}
