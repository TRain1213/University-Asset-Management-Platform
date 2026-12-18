package com.labasset.auth;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysUser;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;

/**
 * 一次请求的数据可见范围（对齐开题报告三角色分工）：
 *
 * 三条规则：
 * 1) 系统管理员（SYSTEM_ADMIN）：管理所有账号、角色与实验室基础数据（不参与器材业务读写）；
 * 2) 资产管理员（ASSET_ADMIN）：管理全校所有实验室的设备、耗材、审核、借还、维修、台账与统计（不管理账号与实验室）；
 * 3) 使用人员（USER）：查看启用实验室公开目录，并仅可查看与操作本人业务记录。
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
        return role == Role.SYSTEM_ADMIN;
    }

    public boolean isAssetAdmin() {
        return role == Role.ASSET_ADMIN;
    }

    /** 列表查询用的实验室过滤：管理员（系统/资产）均不加实验室限制，普通用户按所属实验室收窄。 */
    public Long labFilter() {
        return isAdmin() ? null : labId;
    }

    public boolean canSeeLab(Long targetLabId) {
        if (isAdmin()) {
            return true;
        }
        return labId != null && labId.equals(targetLabId);
    }

    public void requireLabVisible(Long targetLabId) {
        if (!canSeeLab(targetLabId)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资源不存在");
        }
    }

    public boolean canSeeOwnRecord(Long ownerUserId) {
        if (isAdmin()) {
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
