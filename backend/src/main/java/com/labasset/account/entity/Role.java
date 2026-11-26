package com.labasset.account.entity;

/**
 * 账号角色。数据库侧用 VARCHAR(24) + CHECK 约束固定为这三个值，不另建角色字典表（S03）。
 */
public enum Role {
    USER,
    ASSET_ADMIN,
    SYSTEM_ADMIN
}