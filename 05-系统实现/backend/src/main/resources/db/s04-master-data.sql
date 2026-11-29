-- S04 主数据与台账表：设备类别、耗材类别、设备型号、单件设备、耗材品目、资产台账条目
-- 来源：五类设计/04-数据库设计/建表.sql（现行 DDL），本脚本只做「建表 + 补外键」，不改源文件。
-- 范围：sys_device_category / sys_consumable_category / sys_device_model / asset_device / consumable / ledger_entry
-- 不含：CREATE DATABASE、DROP、TRUNCATE、DELETE；不涉及权限变更。
-- 时间口径：所有 DATETIME 字段为 UTC，连接必须固定 +00:00。

SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET SESSION time_zone = '+00:00';
-- sys_device_category
CREATE TABLE `sys_device_category` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `category_code` VARCHAR(32) NOT NULL COMMENT '类别编码',
  `name` VARCHAR(128) NOT NULL COMMENT '类别名称',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否有效',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '类别说明',
  `created_by` BIGINT UNSIGNED NOT NULL COMMENT '创建人',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_sys_device_category_code` (`category_code`),
  UNIQUE KEY `uq_sys_device_category_name` (`name`),
  KEY `ix_sys_device_category_fk3` (`created_by`),
  CONSTRAINT `ck_sys_device_category_enabled` CHECK (`enabled` IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E03 设备类别';

-- sys_consumable_category
CREATE TABLE `sys_consumable_category` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `category_code` VARCHAR(32) NOT NULL COMMENT '类别编码',
  `name` VARCHAR(128) NOT NULL COMMENT '类别名称',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否有效',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '类别说明',
  `created_by` BIGINT UNSIGNED NOT NULL COMMENT '创建人',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_sys_consumable_category_code` (`category_code`),
  UNIQUE KEY `uq_sys_consumable_category_name` (`name`),
  KEY `ix_sys_consumable_category_fk3` (`created_by`),
  CONSTRAINT `ck_sys_consumable_category_enabled` CHECK (`enabled` IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E04 耗材类别';

-- sys_device_model
CREATE TABLE `sys_device_model` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `model_code` VARCHAR(64) NOT NULL COMMENT '型号编码',
  `name` VARCHAR(128) NOT NULL COMMENT '型号名称',
  `device_category_id` BIGINT UNSIGNED NOT NULL COMMENT '设备类别',
  `manufacturer` VARCHAR(128) NULL DEFAULT NULL COMMENT '生产厂商',
  `specification` VARCHAR(255) NULL DEFAULT NULL COMMENT '规格说明',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否有效',
  `created_by` BIGINT UNSIGNED NOT NULL COMMENT '创建人',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_model_code` (`model_code`),
  KEY `ix_sys_device_model_fk2` (`device_category_id`),
  KEY `ix_sys_device_model_fk3` (`created_by`),
  CONSTRAINT `ck_model_enabled` CHECK (`enabled` IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E05 设备型号';

-- asset_device
CREATE TABLE `asset_device` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `asset_no` VARCHAR(64) NOT NULL COMMENT '设备编号',
  `name` VARCHAR(128) NOT NULL COMMENT '设备名称',
  `lab_id` BIGINT UNSIGNED NOT NULL COMMENT '所属实验室',
  `device_model_id` BIGINT UNSIGNED NOT NULL COMMENT '设备型号',
  `serial_no` VARCHAR(128) NULL DEFAULT NULL COMMENT '出厂序列号',
  `location` VARCHAR(255) NULL DEFAULT NULL COMMENT '存放位置',
  `restrict_flag` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '借用限制标记；新报修置1；未修复结案仍为1且本期不受理新报修或解除；仅当前未完成报修明确修复完结可置0',
  `acquired_at` DATETIME(6) NULL DEFAULT NULL COMMENT '购置或登记业务时间；UTC',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '备注',
  `created_by` BIGINT UNSIGNED NOT NULL COMMENT '登记人',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_device_asset_no` (`asset_no`),
  KEY `ix_device_lab_restrict` (`lab_id`, `restrict_flag`),
  KEY `ix_asset_device_fk3` (`device_model_id`),
  KEY `ix_asset_device_fk4` (`created_by`),
  CONSTRAINT `ck_device_restrict` CHECK (`restrict_flag` IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E06 单件设备';

-- consumable
CREATE TABLE `consumable` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `item_code` VARCHAR(64) NOT NULL COMMENT '品目编码',
  `name` VARCHAR(128) NOT NULL COMMENT '耗材名称',
  `lab_id` BIGINT UNSIGNED NOT NULL COMMENT '所属实验室',
  `consumable_category_id` BIGINT UNSIGNED NOT NULL COMMENT '耗材类别',
  `specification` VARCHAR(255) NOT NULL COMMENT '规格',
  `unit` VARCHAR(32) NOT NULL COMMENT '计量单位',
  `stock` BIGINT NOT NULL DEFAULT 0 COMMENT '库存余额；唯一本体余额；初始0，仅入库/发放事务修改',
  `warning_threshold` BIGINT NOT NULL DEFAULT 0 COMMENT '预警阈值；查询时stock<=阈值提示，无定时推送',
  `enabled` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '目录是否有效',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '备注',
  `created_by` BIGINT UNSIGNED NOT NULL COMMENT '登记人',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_consumable_code` (`item_code`),
  KEY `ix_consumable_lab_enabled` (`lab_id`, `enabled`),
  KEY `ix_consumable_fk3` (`consumable_category_id`),
  KEY `ix_consumable_fk4` (`created_by`),
  CONSTRAINT `ck_consumable_stock` CHECK (`stock` >= 0),
  CONSTRAINT `ck_consumable_threshold` CHECK (`warning_threshold` >= 0),
  CONSTRAINT `ck_consumable_enabled` CHECK (`enabled` IN (0,1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E13 耗材品目';

-- ledger_entry
CREATE TABLE `ledger_entry` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `asset_device_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '单件设备',
  `consumable_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '耗材品目',
  `responsible_user_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '责任人',
  `remark` VARCHAR(1000) NULL DEFAULT NULL COMMENT '台账备注',
  `maintained_by` BIGINT UNSIGNED NOT NULL COMMENT '维护人',
  `maintained_at` DATETIME(6) NOT NULL COMMENT '维护时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_ledger_device` (`asset_device_id`),
  UNIQUE KEY `uq_ledger_consumable` (`consumable_id`),
  KEY `ix_ledger_entry_fk3` (`responsible_user_id`),
  KEY `ix_ledger_entry_fk4` (`maintained_by`),
  CONSTRAINT `ck_ledger_target_xor` CHECK ((`asset_device_id` IS NOT NULL AND `consumable_id` IS NULL) OR (`asset_device_id` IS NULL AND `consumable_id` IS NOT NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E22 资产台账条目';

-- 第二阶段：所有表存在后补加外键（逐条取自源 DDL 的 ALTER 段）
ALTER TABLE `sys_device_category` ADD CONSTRAINT `fk_sys_device_category_creator` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `sys_consumable_category` ADD CONSTRAINT `fk_sys_consumable_category_creator` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `sys_device_model` ADD CONSTRAINT `fk_model_category` FOREIGN KEY (`device_category_id`) REFERENCES `sys_device_category` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `sys_device_model` ADD CONSTRAINT `fk_model_creator` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `asset_device` ADD CONSTRAINT `fk_device_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `asset_device` ADD CONSTRAINT `fk_device_model` FOREIGN KEY (`device_model_id`) REFERENCES `sys_device_model` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `asset_device` ADD CONSTRAINT `fk_device_creator` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `consumable` ADD CONSTRAINT `fk_consumable_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `consumable` ADD CONSTRAINT `fk_consumable_category` FOREIGN KEY (`consumable_category_id`) REFERENCES `sys_consumable_category` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `consumable` ADD CONSTRAINT `fk_consumable_creator` FOREIGN KEY (`created_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `ledger_entry` ADD CONSTRAINT `fk_ledger_device` FOREIGN KEY (`asset_device_id`) REFERENCES `asset_device` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `ledger_entry` ADD CONSTRAINT `fk_ledger_consumable` FOREIGN KEY (`consumable_id`) REFERENCES `consumable` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `ledger_entry` ADD CONSTRAINT `fk_ledger_responsible` FOREIGN KEY (`responsible_user_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `ledger_entry` ADD CONSTRAINT `fk_ledger_maintainer` FOREIGN KEY (`maintained_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
