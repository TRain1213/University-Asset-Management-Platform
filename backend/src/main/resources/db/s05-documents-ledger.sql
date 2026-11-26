-- S05 单据与流水：设备申请/借用/归还/报修、耗材申请/入库/发放、审核记录、流水、技术支撑两表
-- 来源：五类设计/04-数据库设计/建表.sql（现行 DDL），本脚本只做「建表 + 补外键」，不改源文件。
-- 范围：本步补齐的 16 张表，与本机已有的 9 张（S03 3 张 + S04 6 张）合为 25 张。
-- 不含：CREATE DATABASE、DROP、TRUNCATE、DELETE；不涉及权限变更；不写业务事务逻辑。
-- 时间口径：所有 DATETIME 字段为 UTC，连接必须固定 +00:00。

SET NAMES utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SET SESSION time_zone = '+00:00';
-- device_apply
CREATE TABLE `device_apply` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `apply_no` VARCHAR(64) NOT NULL COMMENT '申请单号',
  `applicant_id` BIGINT UNSIGNED NOT NULL COMMENT '申请人',
  `lab_id` BIGINT UNSIGNED NOT NULL COMMENT '申请实验室',
  `applicant_name_snapshot` VARCHAR(64) NOT NULL COMMENT '申请人姓名快照',
  `lab_name_snapshot` VARCHAR(128) NOT NULL COMMENT '实验室名称快照',
  `purpose` VARCHAR(500) NOT NULL COMMENT '借用用途',
  `status` VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '审核状态；枚举：PENDING/APPROVED/REJECTED',
  `submitted_at` DATETIME(6) NOT NULL COMMENT '提交时间；UTC',
  `expected_return_at` DATETIME(6) NOT NULL COMMENT '预计归还时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_da_no` (`apply_no`),
  KEY `ix_da_lab_status_time` (`lab_id`, `status`, `submitted_at`),
  KEY `ix_da_applicant_time` (`applicant_id`, `submitted_at`),
  CONSTRAINT `ck_device_apply_status` CHECK (`status` IN ('PENDING', 'APPROVED', 'REJECTED')),
  CONSTRAINT `ck_da_expected` CHECK (`expected_return_at` > `submitted_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E07 设备申请单';

-- device_apply_item
CREATE TABLE `device_apply_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_apply_id` BIGINT UNSIGNED NOT NULL COMMENT '申请单',
  `line_no` INT NOT NULL COMMENT '行号',
  `asset_device_id` BIGINT UNSIGNED NOT NULL COMMENT '单件设备',
  `asset_no_snapshot` VARCHAR(64) NOT NULL COMMENT '设备编号快照',
  `device_name_snapshot` VARCHAR(128) NOT NULL COMMENT '设备名称快照',
  `model_name_snapshot` VARCHAR(128) NOT NULL COMMENT '型号名称快照',
  `category_name_snapshot` VARCHAR(128) NOT NULL COMMENT '类别名称快照',
  `specification_snapshot` VARCHAR(255) NULL DEFAULT NULL COMMENT '规格快照',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '明细备注',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_dai_line` (`device_apply_id`, `line_no`),
  UNIQUE KEY `uq_dai_device` (`device_apply_id`, `asset_device_id`),
  UNIQUE KEY `uq_dai_id_device` (`id`, `asset_device_id`),
  KEY `ix_device_apply_item_fk4` (`asset_device_id`),
  CONSTRAINT `ck_dai_line` CHECK (`line_no` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E08 设备申请明细';

-- asset_borrow
CREATE TABLE `asset_borrow` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_apply_item_id` BIGINT UNSIGNED NOT NULL COMMENT '申请明细',
  `asset_device_id` BIGINT UNSIGNED NOT NULL COMMENT '借用设备',
  `borrower_id` BIGINT UNSIGNED NOT NULL COMMENT '借用人',
  `borrowed_by` BIGINT UNSIGNED NOT NULL COMMENT '借出办理人',
  `borrowed_at` DATETIME(6) NOT NULL COMMENT '实际借出时间；UTC',
  `due_at` DATETIME(6) NOT NULL COMMENT '约定归还时间；UTC',
  `ended_at` DATETIME(6) NULL DEFAULT NULL COMMENT '有效借用终结时间；UTC',
  `active_generated` BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN `ended_at` IS NULL THEN `asset_device_id` ELSE NULL END) STORED COMMENT '有效借用唯一设备键；只读生成列；NULL不占唯一键，非NULL每设备最多一行',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_borrow_item` (`device_apply_item_id`),
  UNIQUE KEY `uq_borrow_active_device` (`active_generated`),
  KEY `ix_borrow_user_end` (`borrower_id`, `ended_at`),
  KEY `ix_asset_borrow_fk4` (`device_apply_item_id`, `asset_device_id`),
  KEY `ix_asset_borrow_fk5` (`asset_device_id`),
  KEY `ix_asset_borrow_fk6` (`borrowed_by`),
  CONSTRAINT `ck_borrow_end` CHECK (`ended_at` IS NULL OR `ended_at` >= `borrowed_at`),
  CONSTRAINT `ck_borrow_due` CHECK (`due_at` > `borrowed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E09 设备借用记录';

-- device_return
CREATE TABLE `device_return` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `borrow_id` BIGINT UNSIGNED NOT NULL COMMENT '借用记录',
  `returned_by` BIGINT UNSIGNED NOT NULL COMMENT '归还提交人',
  `submitted_at` DATETIME(6) NOT NULL COMMENT '提交归还时间；UTC',
  `status` VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '归还状态；枚举：PENDING/CONFIRMED',
  `condition_note` VARCHAR(500) NULL DEFAULT NULL COMMENT '归还状况',
  `confirmed_by` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '归还确认人',
  `confirmed_at` DATETIME(6) NULL DEFAULT NULL COMMENT '确认时间；UTC',
  `confirmation_note` VARCHAR(500) NULL DEFAULT NULL COMMENT '确认说明',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_return_borrow` (`borrow_id`),
  KEY `ix_return_status_time` (`status`, `submitted_at`),
  KEY `ix_device_return_fk3` (`returned_by`),
  KEY `ix_device_return_fk4` (`confirmed_by`),
  CONSTRAINT `ck_return_status` CHECK (`status` IN ('PENDING', 'CONFIRMED')),
  CONSTRAINT `ck_return_confirmation` CHECK ((`status` = 'PENDING' AND `confirmed_by` IS NULL AND `confirmed_at` IS NULL) OR (`status` = 'CONFIRMED' AND `confirmed_by` IS NOT NULL AND `confirmed_at` IS NOT NULL AND `confirmed_at` >= `submitted_at`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E10 设备归还记录';

-- device_repair_report
CREATE TABLE `device_repair_report` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `report_no` VARCHAR(64) NOT NULL COMMENT '报修单号',
  `asset_device_id` BIGINT UNSIGNED NOT NULL COMMENT '报修设备',
  `lab_id` BIGINT UNSIGNED NOT NULL COMMENT '实验室',
  `reporter_id` BIGINT UNSIGNED NOT NULL COMMENT '报修人',
  `source_return_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '来源归还记录',
  `device_name_snapshot` VARCHAR(128) NOT NULL COMMENT '设备名称快照',
  `lab_name_snapshot` VARCHAR(128) NOT NULL COMMENT '实验室名称快照',
  `fault_description` VARCHAR(1000) NOT NULL COMMENT '故障描述',
  `reported_at` DATETIME(6) NOT NULL COMMENT '报修时间；UTC',
  `status` VARCHAR(24) NOT NULL DEFAULT 'REPORTED' COMMENT '报修状态；枚举：REPORTED/PROCESSING/COMPLETED',
  `closed_at` DATETIME(6) NULL DEFAULT NULL COMMENT '结案时间；UTC',
  `open_device_generated` BIGINT UNSIGNED GENERATED ALWAYS AS (CASE WHEN `status` IN ('REPORTED','PROCESSING') THEN `asset_device_id` ELSE NULL END) STORED COMMENT '未结案报修唯一设备键；只读生成列；每设备最多一张未完成报修',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_report_no` (`report_no`),
  UNIQUE KEY `uq_report_open_device` (`open_device_generated`),
  UNIQUE KEY `uq_report_source_return` (`source_return_id`),
  KEY `ix_report_lab_status` (`lab_id`, `status`, `reported_at`),
  KEY `ix_device_repair_report_fk5` (`asset_device_id`),
  KEY `ix_device_repair_report_fk6` (`reporter_id`),
  CONSTRAINT `ck_report_status` CHECK (`status` IN ('REPORTED', 'PROCESSING', 'COMPLETED')),
  CONSTRAINT `ck_report_close` CHECK ((`status` IN ('REPORTED','PROCESSING') AND `closed_at` IS NULL) OR (`status` = 'COMPLETED' AND `closed_at` IS NOT NULL AND `closed_at` >= `reported_at`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E11 设备报修单';

-- device_repair_record
CREATE TABLE `device_repair_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `repair_report_id` BIGINT UNSIGNED NOT NULL COMMENT '报修单',
  `repairer_name` VARCHAR(128) NOT NULL COMMENT '维修人或单位',
  `handled_by` BIGINT UNSIGNED NOT NULL COMMENT '结案办理人',
  `result` VARCHAR(24) NOT NULL COMMENT '维修结果；枚举：REPAIRED/UNREPAIRED',
  `process_note` VARCHAR(1000) NOT NULL COMMENT '处理经过及结论',
  `cost` DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '维修费用；非财务结算模块；非负金额',
  `finished_at` DATETIME(6) NOT NULL COMMENT '最终处理时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_repair_record_report` (`repair_report_id`),
  KEY `ix_device_repair_record_fk2` (`handled_by`),
  CONSTRAINT `ck_repair_record_result` CHECK (`result` IN ('REPAIRED', 'UNREPAIRED')),
  CONSTRAINT `ck_repair_cost` CHECK (`cost` >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E12 维修处理记录';

-- consumable_apply
CREATE TABLE `consumable_apply` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `apply_no` VARCHAR(64) NOT NULL COMMENT '申请单号',
  `applicant_id` BIGINT UNSIGNED NOT NULL COMMENT '申请人',
  `lab_id` BIGINT UNSIGNED NOT NULL COMMENT '申请实验室',
  `applicant_name_snapshot` VARCHAR(64) NOT NULL COMMENT '申请人姓名快照',
  `lab_name_snapshot` VARCHAR(128) NOT NULL COMMENT '实验室名称快照',
  `purpose` VARCHAR(500) NOT NULL COMMENT '领用用途',
  `status` VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '审核状态；枚举：PENDING/APPROVED/REJECTED',
  `submitted_at` DATETIME(6) NOT NULL COMMENT '提交时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  `updated_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '最近修改时间；服务端在修改语句中显式写入UTC时间，不使用本字段充当乐观锁',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_ca_no` (`apply_no`),
  KEY `ix_ca_lab_status_time` (`lab_id`, `status`, `submitted_at`),
  KEY `ix_ca_user_time` (`applicant_id`, `submitted_at`),
  CONSTRAINT `ck_consumable_apply_status` CHECK (`status` IN ('PENDING', 'APPROVED', 'REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E14 耗材申请单';

-- consumable_apply_item
CREATE TABLE `consumable_apply_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `consumable_apply_id` BIGINT UNSIGNED NOT NULL COMMENT '申请单',
  `consumable_id` BIGINT UNSIGNED NOT NULL COMMENT '耗材品目',
  `applied_quantity` INT NOT NULL COMMENT '申请数量',
  `approved_quantity` INT NULL DEFAULT NULL COMMENT '批准数量；待审/驳回NULL；通过必须等于申请量，跨表状态由事务校验',
  `consumable_name_snapshot` VARCHAR(128) NOT NULL COMMENT '耗材名称快照',
  `specification_snapshot` VARCHAR(255) NOT NULL COMMENT '规格快照',
  `unit_snapshot` VARCHAR(32) NOT NULL COMMENT '单位快照',
  `category_name_snapshot` VARCHAR(128) NOT NULL COMMENT '类别名称快照',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '明细备注',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_cai_header` (`consumable_apply_id`),
  KEY `ix_consumable_apply_item_fk2` (`consumable_id`),
  CONSTRAINT `ck_cai_quantity` CHECK (`applied_quantity` > 0),
  CONSTRAINT `ck_cai_approved` CHECK (`approved_quantity` IS NULL OR `approved_quantity` = `applied_quantity`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E15 耗材申请明细';

-- stock_in_order
CREATE TABLE `stock_in_order` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_no` VARCHAR(64) NOT NULL COMMENT '入库单号',
  `lab_id` BIGINT UNSIGNED NOT NULL COMMENT '入库实验室',
  `lab_name_snapshot` VARCHAR(128) NOT NULL COMMENT '实验室名称快照',
  `posted_by` BIGINT UNSIGNED NOT NULL COMMENT '入库办理人',
  `posted_at` DATETIME(6) NOT NULL COMMENT '入库业务时间；UTC',
  `source_note` VARCHAR(255) NULL DEFAULT NULL COMMENT '来源说明',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '单据备注',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_in_no` (`order_no`),
  KEY `ix_in_lab_time` (`lab_id`, `posted_at`),
  KEY `ix_stock_in_order_fk3` (`posted_by`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E16 耗材入库单';

-- stock_in_order_item
CREATE TABLE `stock_in_order_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `stock_in_order_id` BIGINT UNSIGNED NOT NULL COMMENT '入库单',
  `consumable_id` BIGINT UNSIGNED NOT NULL COMMENT '耗材品目',
  `quantity` INT NOT NULL COMMENT '入库数量',
  `consumable_name_snapshot` VARCHAR(128) NOT NULL COMMENT '耗材名称快照',
  `specification_snapshot` VARCHAR(255) NOT NULL COMMENT '规格快照',
  `unit_snapshot` VARCHAR(32) NOT NULL COMMENT '单位快照',
  `category_name_snapshot` VARCHAR(128) NOT NULL COMMENT '类别名称快照',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '明细备注',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_ini_header` (`stock_in_order_id`),
  KEY `ix_stock_in_order_item_fk2` (`consumable_id`),
  CONSTRAINT `ck_ini_quantity` CHECK (`quantity` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E17 耗材入库明细';

-- stock_issue_order
CREATE TABLE `stock_issue_order` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `order_no` VARCHAR(64) NOT NULL COMMENT '发放单号',
  `consumable_apply_id` BIGINT UNSIGNED NOT NULL COMMENT '来源申请单',
  `lab_id` BIGINT UNSIGNED NOT NULL COMMENT '发放实验室',
  `lab_name_snapshot` VARCHAR(128) NOT NULL COMMENT '实验室名称快照',
  `recipient_id` BIGINT UNSIGNED NOT NULL COMMENT '领用人',
  `recipient_name_snapshot` VARCHAR(64) NOT NULL COMMENT '领用人姓名快照',
  `issued_by` BIGINT UNSIGNED NOT NULL COMMENT '发放办理人',
  `issued_at` DATETIME(6) NOT NULL COMMENT '发放业务时间；UTC',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '单据备注',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_issue_no` (`order_no`),
  UNIQUE KEY `uq_issue_apply` (`consumable_apply_id`),
  KEY `ix_issue_lab_time` (`lab_id`, `issued_at`),
  KEY `ix_stock_issue_order_fk4` (`recipient_id`),
  KEY `ix_stock_issue_order_fk5` (`issued_by`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E18 耗材发放单';

-- stock_issue_order_item
CREATE TABLE `stock_issue_order_item` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `stock_issue_order_id` BIGINT UNSIGNED NOT NULL COMMENT '发放单',
  `consumable_apply_item_id` BIGINT UNSIGNED NOT NULL COMMENT '来源申请明细',
  `consumable_id` BIGINT UNSIGNED NOT NULL COMMENT '耗材品目',
  `quantity` INT NOT NULL COMMENT '实际发放数量',
  `consumable_name_snapshot` VARCHAR(128) NOT NULL COMMENT '耗材名称快照',
  `specification_snapshot` VARCHAR(255) NOT NULL COMMENT '规格快照',
  `unit_snapshot` VARCHAR(32) NOT NULL COMMENT '单位快照',
  `category_name_snapshot` VARCHAR(128) NOT NULL COMMENT '类别名称快照',
  `remark` VARCHAR(500) NULL DEFAULT NULL COMMENT '明细备注',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_issi_header` (`stock_issue_order_id`),
  UNIQUE KEY `uq_issi_apply_item` (`consumable_apply_item_id`),
  KEY `ix_stock_issue_order_item_fk3` (`consumable_id`),
  CONSTRAINT `ck_issi_quantity` CHECK (`quantity` > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E19 耗材发放明细';

-- stock_record
CREATE TABLE `stock_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `consumable_id` BIGINT UNSIGNED NOT NULL COMMENT '耗材品目',
  `stock_in_order_item_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '入库明细',
  `stock_issue_order_item_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '发放明细',
  `direction` VARCHAR(24) NOT NULL COMMENT '库存方向；枚举：IN/OUT',
  `quantity_delta` BIGINT NOT NULL COMMENT '库存净变动；入库正数/发放负数；来源明细数量一致由事务校验',
  `stock_before` BIGINT NOT NULL COMMENT '变动前余额快照',
  `stock_after` BIGINT NOT NULL COMMENT '变动后余额快照',
  `operated_by` BIGINT UNSIGNED NOT NULL COMMENT '办理人',
  `occurred_at` DATETIME(6) NOT NULL COMMENT '变动业务时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_stock_in` (`stock_in_order_item_id`),
  UNIQUE KEY `uq_stock_issue` (`stock_issue_order_item_id`),
  KEY `ix_stock_material_time` (`consumable_id`, `occurred_at`, `id`),
  KEY `ix_stock_record_fk4` (`operated_by`),
  CONSTRAINT `ck_stock_source_xor` CHECK ((`stock_in_order_item_id` IS NOT NULL AND `stock_issue_order_item_id` IS NULL) OR (`stock_in_order_item_id` IS NULL AND `stock_issue_order_item_id` IS NOT NULL)),
  CONSTRAINT `ck_stock_direction_enum` CHECK (`direction` IN ('IN', 'OUT')),
  CONSTRAINT `ck_stock_direction` CHECK ((`direction` = 'IN' AND `stock_in_order_item_id` IS NOT NULL AND `quantity_delta` > 0) OR (`direction` = 'OUT' AND `stock_issue_order_item_id` IS NOT NULL AND `quantity_delta` < 0)),
  CONSTRAINT `ck_stock_balance` CHECK (`stock_before` >= 0 AND `stock_after` >= 0 AND `stock_after` = `stock_before` + `quantity_delta`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E20 库存变动流水';

-- audit_record
CREATE TABLE `audit_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `device_apply_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '设备申请单',
  `consumable_apply_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '耗材申请单',
  `reviewer_id` BIGINT UNSIGNED NOT NULL COMMENT '审核人',
  `decision` VARCHAR(24) NOT NULL COMMENT '审核结论；枚举：APPROVED/REJECTED',
  `reason` VARCHAR(500) NULL DEFAULT NULL COMMENT '审核意见',
  `reviewed_at` DATETIME(6) NOT NULL COMMENT '审核时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_audit_device` (`device_apply_id`),
  UNIQUE KEY `uq_audit_consumable` (`consumable_apply_id`),
  KEY `ix_audit_reviewer_time` (`reviewer_id`, `reviewed_at`),
  CONSTRAINT `ck_audit_target_xor` CHECK ((`device_apply_id` IS NOT NULL AND `consumable_apply_id` IS NULL) OR (`device_apply_id` IS NULL AND `consumable_apply_id` IS NOT NULL)),
  CONSTRAINT `ck_audit_decision` CHECK (`decision` IN ('APPROVED', 'REJECTED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='E21 审核记录';

-- sys_request_token
CREATE TABLE `sys_request_token` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `user_id` BIGINT UNSIGNED NOT NULL COMMENT '调用账号',
  `action_route` VARCHAR(160) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '动作路由模板；含HTTP方法，例如POST /device-applies/{id}/borrow；不是原始URL',
  `idempotency_key` VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '幂等键；不可含口令/令牌；日志不复制此值',
  `request_hash` BINARY(32) NOT NULL COMMENT '规范请求SHA256摘要',
  `state` VARCHAR(24) NOT NULL DEFAULT 'IN_PROGRESS' COMMENT '处理状态；枚举：IN_PROGRESS/SUCCEEDED',
  `http_status` SMALLINT UNSIGNED NULL DEFAULT NULL COMMENT '成功响应状态码',
  `response_json` JSON NULL DEFAULT NULL COMMENT '重放响应体；只存安全业务结果，不含密码、会话、CSRF或敏感响应头',
  `resource_type` VARCHAR(64) NULL DEFAULT NULL COMMENT '结果资源类型',
  `resource_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '结果资源标识快照',
  `completed_at` DATETIME(6) NULL DEFAULT NULL COMMENT '成功完成时间；UTC',
  `expires_at` DATETIME(6) NULL DEFAULT NULL COMMENT '可清理时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uq_request_identity` (`user_id`, `action_route`, `idempotency_key`),
  KEY `ix_request_expiry` (`expires_at`),
  CONSTRAINT `ck_request_state` CHECK (`state` IN ('IN_PROGRESS', 'SUCCEEDED')),
  CONSTRAINT `ck_request_result` CHECK ((`state` = 'IN_PROGRESS' AND `http_status` IS NULL AND `response_json` IS NULL AND `completed_at` IS NULL) OR (`state` = 'SUCCEEDED' AND `http_status` IS NOT NULL AND `http_status` BETWEEN 200 AND 299 AND `response_json` IS NOT NULL AND `completed_at` IS NOT NULL)),
  CONSTRAINT `ck_request_expiry` CHECK (`expires_at` IS NULL OR `expires_at` > `created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='T02 幂等请求记录';

-- biz_log
CREATE TABLE `biz_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `actor_id` BIGINT UNSIGNED NOT NULL COMMENT '操作账号',
  `actor_name_snapshot` VARCHAR(64) NOT NULL COMMENT '操作人姓名快照',
  `action` VARCHAR(96) NOT NULL COMMENT '动作标识',
  `object_type` VARCHAR(64) NOT NULL COMMENT '对象类型快照',
  `object_id` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '对象标识快照',
  `object_label_snapshot` VARCHAR(255) NULL DEFAULT NULL COMMENT '对象标签快照',
  `lab_id_snapshot` BIGINT UNSIGNED NULL DEFAULT NULL COMMENT '实验室标识快照',
  `lab_name_snapshot` VARCHAR(128) NULL DEFAULT NULL COMMENT '实验室名称快照',
  `detail_json` JSON NULL DEFAULT NULL COMMENT '脱敏业务摘要；严禁密码、会话令牌、CSRF token、幂等键和完整原始请求',
  `occurred_at` DATETIME(6) NOT NULL COMMENT '操作时间；UTC',
  `created_at` DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '创建时间；UTC；连接必须固定 +00:00',
  PRIMARY KEY (`id`),
  KEY `ix_log_actor_time` (`actor_id`, `occurred_at`),
  KEY `ix_log_object` (`object_type`, `object_id`),
  KEY `ix_log_lab_time` (`lab_id_snapshot`, `occurred_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='T03 业务操作日志';

-- 第二阶段：所有表存在后补加外键（逐条取自源 DDL 的 ALTER 段）
ALTER TABLE `device_apply` ADD CONSTRAINT `fk_da_applicant` FOREIGN KEY (`applicant_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_apply` ADD CONSTRAINT `fk_da_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_apply_item` ADD CONSTRAINT `fk_dai_header` FOREIGN KEY (`device_apply_id`) REFERENCES `device_apply` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_apply_item` ADD CONSTRAINT `fk_dai_device` FOREIGN KEY (`asset_device_id`) REFERENCES `asset_device` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `asset_borrow` ADD CONSTRAINT `fk_borrow_item_device` FOREIGN KEY (`device_apply_item_id`, `asset_device_id`) REFERENCES `device_apply_item` (`id`, `asset_device_id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `asset_borrow` ADD CONSTRAINT `fk_borrow_device` FOREIGN KEY (`asset_device_id`) REFERENCES `asset_device` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `asset_borrow` ADD CONSTRAINT `fk_borrow_borrower` FOREIGN KEY (`borrower_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `asset_borrow` ADD CONSTRAINT `fk_borrow_operator` FOREIGN KEY (`borrowed_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_return` ADD CONSTRAINT `fk_return_borrow` FOREIGN KEY (`borrow_id`) REFERENCES `asset_borrow` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_return` ADD CONSTRAINT `fk_return_submitter` FOREIGN KEY (`returned_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_return` ADD CONSTRAINT `fk_return_confirmer` FOREIGN KEY (`confirmed_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_repair_report` ADD CONSTRAINT `fk_report_device` FOREIGN KEY (`asset_device_id`) REFERENCES `asset_device` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_repair_report` ADD CONSTRAINT `fk_report_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_repair_report` ADD CONSTRAINT `fk_report_reporter` FOREIGN KEY (`reporter_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_repair_report` ADD CONSTRAINT `fk_report_return` FOREIGN KEY (`source_return_id`) REFERENCES `device_return` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_repair_record` ADD CONSTRAINT `fk_repair_record_report` FOREIGN KEY (`repair_report_id`) REFERENCES `device_repair_report` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `device_repair_record` ADD CONSTRAINT `fk_repair_record_handler` FOREIGN KEY (`handled_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `consumable_apply` ADD CONSTRAINT `fk_ca_applicant` FOREIGN KEY (`applicant_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `consumable_apply` ADD CONSTRAINT `fk_ca_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `consumable_apply_item` ADD CONSTRAINT `fk_cai_header` FOREIGN KEY (`consumable_apply_id`) REFERENCES `consumable_apply` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `consumable_apply_item` ADD CONSTRAINT `fk_cai_material` FOREIGN KEY (`consumable_id`) REFERENCES `consumable` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_in_order` ADD CONSTRAINT `fk_in_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_in_order` ADD CONSTRAINT `fk_in_poster` FOREIGN KEY (`posted_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_in_order_item` ADD CONSTRAINT `fk_ini_header` FOREIGN KEY (`stock_in_order_id`) REFERENCES `stock_in_order` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_in_order_item` ADD CONSTRAINT `fk_ini_material` FOREIGN KEY (`consumable_id`) REFERENCES `consumable` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_issue_order` ADD CONSTRAINT `fk_issue_apply` FOREIGN KEY (`consumable_apply_id`) REFERENCES `consumable_apply` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_issue_order` ADD CONSTRAINT `fk_issue_lab` FOREIGN KEY (`lab_id`) REFERENCES `sys_lab` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_issue_order` ADD CONSTRAINT `fk_issue_recipient` FOREIGN KEY (`recipient_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_issue_order` ADD CONSTRAINT `fk_issue_operator` FOREIGN KEY (`issued_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_issue_order_item` ADD CONSTRAINT `fk_issi_header` FOREIGN KEY (`stock_issue_order_id`) REFERENCES `stock_issue_order` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_issue_order_item` ADD CONSTRAINT `fk_issi_apply_item` FOREIGN KEY (`consumable_apply_item_id`) REFERENCES `consumable_apply_item` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_issue_order_item` ADD CONSTRAINT `fk_issi_material` FOREIGN KEY (`consumable_id`) REFERENCES `consumable` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_record` ADD CONSTRAINT `fk_stock_material` FOREIGN KEY (`consumable_id`) REFERENCES `consumable` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_record` ADD CONSTRAINT `fk_stock_in` FOREIGN KEY (`stock_in_order_item_id`) REFERENCES `stock_in_order_item` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_record` ADD CONSTRAINT `fk_stock_issue` FOREIGN KEY (`stock_issue_order_item_id`) REFERENCES `stock_issue_order_item` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `stock_record` ADD CONSTRAINT `fk_stock_operator` FOREIGN KEY (`operated_by`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `audit_record` ADD CONSTRAINT `fk_audit_device` FOREIGN KEY (`device_apply_id`) REFERENCES `device_apply` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `audit_record` ADD CONSTRAINT `fk_audit_consumable` FOREIGN KEY (`consumable_apply_id`) REFERENCES `consumable_apply` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `audit_record` ADD CONSTRAINT `fk_audit_reviewer` FOREIGN KEY (`reviewer_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
ALTER TABLE `sys_request_token` ADD CONSTRAINT `fk_request_user` FOREIGN KEY (`user_id`) REFERENCES `sys_user` (`id`) ON DELETE CASCADE ON UPDATE RESTRICT;
ALTER TABLE `biz_log` ADD CONSTRAINT `fk_log_actor` FOREIGN KEY (`actor_id`) REFERENCES `sys_user` (`id`) ON DELETE RESTRICT ON UPDATE RESTRICT;
