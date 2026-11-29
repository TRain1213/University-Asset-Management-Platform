-- S03 建表脚本：账号（E01）、实验室（E02）、认证会话（T01）三张表及其外键。
-- 来源：五类设计\04-数据库设计\建表.sql 的对应片段，逐字照录，未改任何列/约束/注释；
--       仅取本步所需的三张表与三条与它们相关的外键，其余 22 张表属后续步骤（S04 起）。
-- 目标：MySQL 8.0.16+ / InnoDB；执行前由调用方选定空 schema（本步为 lab_asset_dev），脚本不含 CREATE DATABASE/DROP/TRUNCATE/DELETE。
-- 时区：所有 DATETIME(6) 均为 UTC，连接显式 +00:00。
-- 顺序：先建两张无外部依赖的表，再加外键——sys_lab 与 sys_user 互相引用，故外键放在表后单独 ALTER。
SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET SESSION time_zone = '+00:00';

-- E02 实验室（先建：sys_user.lab_id 依赖它）
CREATE TABLE `sys_lab` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `lab_code` VARCHAR(32) NOT NULL COMMENT '实验室编码',
  `name` VARCHAR(128) NOT NULL COMMENT '实验室名称',
  `location` VARCHAR(255) NULL DEFAULT NULL COMMENT '位置',
  `responsible_user_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '实验室负责人',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否有效',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '备注',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_lab_code` (`lab_code`),
  KEY `ix_sys_lab_fk2` (`responsible_user_id`),
  CONSTRAINT `ck_lab_enabled` CHECK (`enabled` IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E02 实验室';

-- E01 人员账号
CREATE TABLE `sys_user` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username` VARCHAR(64) NOT NULL COMMENT '登录名；大小写不敏感全局唯一；服务端规范化并拒绝空白',
  `password_hash` VARCHAR(255) NOT NULL COMMENT '密码哈希；只存带算法参数的安全密码哈希，不存明文',
  `display_name` VARCHAR(64) NOT NULL COMMENT '姓名',
  `role` VARCHAR(24) NOT NULL COMMENT '角色；枚举：USER/ASSET_ADMIN/SYSTEM_ADMIN',
  `lab_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '所属或负责实验室',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否有效',
  `auth_version` BIGINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '当前授权版本；授权或凭据变更在账号行锁下递增',
  `contact` VARCHAR(128) NULL DEFAULT NULL COMMENT '联系方式',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_user_username` (`username`),
  KEY `ix_user_role_enabled` (`role`, `enabled`),
  KEY `ix_sys_user_fk3` (`lab_id`),
  CONSTRAINT `ck_user_role` CHECK (`role` IN ('USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN')),
  CONSTRAINT `ck_user_enabled` CHECK (`enabled` IN (0,1)),
  CONSTRAINT `ck_user_lab_role` CHECK ((`role` = 'ASSET_ADMIN' AND `lab_id` IS NOT NULL) OR (`role` = 'SYSTEM_ADMIN' AND `lab_id` IS NULL) OR `role` = 'USER')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E01 人员账号';

-- T01 登录会话
CREATE TABLE `sys_session` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '账号',
  `auth_version` BIGINT UNSIGNED NOT NULL COMMENT '签发时授权版本；取持锁账号行当前值',
  `token_hash` BINARY(32) NOT NULL COMMENT '会话令牌SHA256摘要',
  `csrf_token_hash` BINARY(32) NOT NULL COMMENT 'CSRF令牌摘要',
  `expires_at` DATETIME(6) NOT NULL COMMENT '失效时间；UTC',
  `revoked_at` DATETIME(6) NULL DEFAULT NULL COMMENT '撤销时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_session_hash` (`token_hash`),
  KEY `ix_session_expiry` (`expires_at`),
  KEY `ix_sys_session_fk3` (`user_id`),
  CONSTRAINT `ck_session_expiry` CHECK (`expires_at` > `created_at`),
  CONSTRAINT `ck_session_revoke` CHECK (`revoked_at` IS NULL OR `revoked_at` >= `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='T01 登录会话';

-- 外键：账号所属实验室、实验室负责人、会话所属账号
ALTER TABLE `sys_user` ADD CONSTRAINT `fk_user_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `sys_lab` ADD CONSTRAINT `fk_lab_responsible` FOREIGN KEY (`responsible_user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `sys_session` ADD CONSTRAINT `fk_session_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT;
