package com.labasset.auth;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysUser;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;

/**
 * 一次请求的数据可见范围（S11）。
 *
 * 三条规则：
 * 1) 系统管理员看全部；
 * 2) 资产管理员只看自己负责的实验室；
 * 3) 使用人员只看本人记录。
 *
 * 越界一律按「对象不存在」处理（404 NOT_FOUND），不返回 403——避免通过状态码探出别人的记录是否存在。
 */
public record AccessScope(Role role, Long labId, Long userId) {

    public static AccessScope of(SysUser user) {
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
        }
        return new AccessScope(user.getRole(), user.getLabId(), user.getId());
    }

    public boolean isAdmin() {
        return role == Role.SYSTEM_ADMIN || role == Role.ASSET_ADMIN;
    }

    public boolean isSystemAdmin() {
        return isAdmin();
    }

    public boolean isAssetAdmin() {
        return false;
    }

    /** 列表查询用的实验室过滤：系统管理员不加条件，其余返回自己的实验室（使用人员也按实验室收窄）。 */
    public Long labFilter() {
        return isSystemAdmin() ? null : labId;
    }

    public boolean canSeeLab(Long targetLabId) {
        if (isSystemAdmin()) {
            return true;
        }
        if (isAssetAdmin()) {
            return labId != null && labId.equals(targetLabId);
        }
        return labId != null && labId.equals(targetLabId);
    }

    public void requireLabVisible(Long targetLabId) {
        if (!canSeeLab(targetLabId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资源不存在");
        }
    }

    public boolean canSeeOwnRecord(Long ownerUserId) {
        if (isSystemAdmin()) {
            return true;
        }
        return userId != null && userId.equals(ownerUserId);
    }

    public void requireOwnRecord(Long ownerUserId) {
        if (!canSeeOwnRecord(ownerUserId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资源不存在");
        }
    }
}
