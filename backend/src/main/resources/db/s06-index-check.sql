-- S06 索引与约束核对脚本（只读）
-- 依据：五类设计\04-数据库设计\建表.sql（现行 DDL，指纹 274fd701…）
-- 说明：S03—S05 建表时 DDL 内的索引与约束已随 CREATE TABLE / ALTER TABLE 全部落库，
--       S06 不新增、不重建任何索引（施工单要求"不自行新增索引"）。
--       本脚本只比对"应在"与"实际有"，缺失才输出行；无输出即无差异。
SET NAMES utf8mb4;

DROP TEMPORARY TABLE IF EXISTS s06_expected_index;
CREATE TEMPORARY TABLE s06_expected_index (
  table_name VARCHAR(64) NOT NULL,
  key_name   VARCHAR(64) NOT NULL,
  kind       VARCHAR(16) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO s06_expected_index (table_name, key_name, kind) VALUES
('sys_user','uq_user_username','UNIQUE'),
('sys_user','ix_user_role_enabled','KEY'),
('sys_user','ix_sys_user_fk3','KEY'),
('sys_lab','uq_lab_code','UNIQUE'),
('sys_lab','ix_sys_lab_fk2','KEY'),
('sys_device_category','uq_sys_device_category_code','UNIQUE'),
('sys_device_category','uq_sys_device_category_name','UNIQUE'),
('sys_device_category','ix_sys_device_category_fk3','KEY'),
('sys_consumable_category','uq_sys_consumable_category_code','UNIQUE'),
('sys_consumable_category','uq_sys_consumable_category_name','UNIQUE'),
('sys_consumable_category','ix_sys_consumable_category_fk3','KEY'),
('sys_device_model','uq_model_code','UNIQUE'),
('sys_device_model','ix_sys_device_model_fk2','KEY'),
('sys_device_model','ix_sys_device_model_fk3','KEY'),
('asset_device','uq_device_asset_no','UNIQUE'),
('asset_device','ix_device_lab_restrict','KEY'),
('asset_device','ix_asset_device_fk3','KEY'),
('asset_device','ix_asset_device_fk4','KEY'),
('device_apply','uq_da_no','UNIQUE'),
('device_apply','ix_da_lab_status_time','KEY'),
('device_apply','ix_da_applicant_time','KEY'),
('device_apply_item','uq_dai_line','UNIQUE'),
('device_apply_item','uq_dai_device','UNIQUE'),
('device_apply_item','uq_dai_id_device','UNIQUE'),
('device_apply_item','ix_device_apply_item_fk4','KEY'),
('asset_borrow','uq_borrow_item','UNIQUE'),
('asset_borrow','uq_borrow_active_device','UNIQUE'),
('asset_borrow','ix_borrow_user_end','KEY'),
('asset_borrow','ix_asset_borrow_fk4','KEY'),
('asset_borrow','ix_asset_borrow_fk5','KEY'),
('asset_borrow','ix_asset_borrow_fk6','KEY'),
('device_return','uq_return_borrow','UNIQUE'),
('device_return','ix_return_status_time','KEY'),
('device_return','ix_device_return_fk3','KEY'),
('device_return','ix_device_return_fk4','KEY'),
('device_repair_report','uq_report_no','UNIQUE'),
('device_repair_report','uq_report_open_device','UNIQUE'),
('device_repair_report','uq_report_source_return','UNIQUE'),
('device_repair_report','ix_report_lab_status','KEY'),
('device_repair_report','ix_device_repair_report_fk5','KEY'),
('device_repair_report','ix_device_repair_report_fk6','KEY'),
('device_repair_record','uq_repair_record_report','UNIQUE'),
('device_repair_record','ix_device_repair_record_fk2','KEY'),
('consumable','uq_consumable_code','UNIQUE'),
('consumable','ix_consumable_lab_enabled','KEY'),
('consumable','ix_consumable_fk3','KEY'),
('consumable','ix_consumable_fk4','KEY'),
('consumable_apply','uq_ca_no','UNIQUE'),
('consumable_apply','ix_ca_lab_status_time','KEY'),
('consumable_apply','ix_ca_user_time','KEY'),
('consumable_apply_item','uq_cai_header','UNIQUE'),
('consumable_apply_item','ix_consumable_apply_item_fk2','KEY'),
('stock_in_order','uq_in_no','UNIQUE'),
('stock_in_order','ix_in_lab_time','KEY'),
('stock_in_order','ix_stock_in_order_fk3','KEY'),
('stock_in_order_item','uq_ini_header','UNIQUE'),
('stock_in_order_item','ix_stock_in_order_item_fk2','KEY'),
('stock_issue_order','uq_issue_no','UNIQUE'),
('stock_issue_order','uq_issue_apply','UNIQUE'),
('stock_issue_order','ix_issue_lab_time','KEY'),
('stock_issue_order','ix_stock_issue_order_fk4','KEY'),
('stock_issue_order','ix_stock_issue_order_fk5','KEY'),
('stock_issue_order_item','uq_issi_header','UNIQUE'),
('stock_issue_order_item','uq_issi_apply_item','UNIQUE'),
('stock_issue_order_item','ix_stock_issue_order_item_fk3','KEY'),
('stock_record','uq_stock_in','UNIQUE'),
('stock_record','uq_stock_issue','UNIQUE'),
('stock_record','ix_stock_material_time','KEY'),
('stock_record','ix_stock_record_fk4','KEY'),
('audit_record','uq_audit_device','UNIQUE'),
('audit_record','uq_audit_consumable','UNIQUE'),
('audit_record','ix_audit_reviewer_time','KEY'),
('ledger_entry','uq_ledger_device','UNIQUE'),
('ledger_entry','uq_ledger_consumable','UNIQUE'),
('ledger_entry','ix_ledger_entry_fk3','KEY'),
('ledger_entry','ix_ledger_entry_fk4','KEY'),
('sys_session','uq_session_hash','UNIQUE'),
('sys_session','ix_session_expiry','KEY'),
('sys_session','ix_sys_session_fk3','KEY'),
('sys_request_token','uq_request_identity','UNIQUE'),
('sys_request_token','ix_request_expiry','KEY'),
('biz_log','ix_log_actor_time','KEY'),
('biz_log','ix_log_object','KEY'),
('biz_log','ix_log_lab_time','KEY');

DROP TEMPORARY TABLE IF EXISTS s06_expected_constraint;
CREATE TEMPORARY TABLE s06_expected_constraint (
  table_name      VARCHAR(64) NOT NULL,
  constraint_name VARCHAR(64) NOT NULL,
  kind            VARCHAR(16) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO s06_expected_constraint (table_name, constraint_name, kind) VALUES
('sys_user','uq_user_username','UNIQUE'),
('sys_user','ck_user_role','CHECK'),
('sys_user','ck_user_enabled','CHECK'),
('sys_user','ck_user_lab_role','CHECK'),
('sys_lab','uq_lab_code','UNIQUE'),
('sys_lab','ck_lab_enabled','CHECK'),
('sys_device_category','uq_sys_device_category_code','UNIQUE'),
('sys_device_category','uq_sys_device_category_name','UNIQUE'),
('sys_device_category','ck_sys_device_category_enabled','CHECK'),
('sys_consumable_category','uq_sys_consumable_category_code','UNIQUE'),
('sys_consumable_category','uq_sys_consumable_category_name','UNIQUE'),
('sys_consumable_category','ck_sys_consumable_category_enabled','CHECK'),
('sys_device_model','uq_model_code','UNIQUE'),
('sys_device_model','ck_model_enabled','CHECK'),
('asset_device','uq_device_asset_no','UNIQUE'),
('asset_device','ck_device_restrict','CHECK'),
('device_apply','uq_da_no','UNIQUE'),
('device_apply','ck_device_apply_status','CHECK'),
('device_apply','ck_da_expected','CHECK'),
('device_apply_item','uq_dai_line','UNIQUE'),
('device_apply_item','uq_dai_device','UNIQUE'),
('device_apply_item','uq_dai_id_device','UNIQUE'),
('device_apply_item','ck_dai_line','CHECK'),
('asset_borrow','uq_borrow_item','UNIQUE'),
('asset_borrow','uq_borrow_active_device','UNIQUE'),
('asset_borrow','ck_borrow_end','CHECK'),
('asset_borrow','ck_borrow_due','CHECK'),
('device_return','uq_return_borrow','UNIQUE'),
('device_return','ck_return_status','CHECK'),
('device_return','ck_return_confirmation','CHECK'),
('device_repair_report','uq_report_no','UNIQUE'),
('device_repair_report','uq_report_open_device','UNIQUE'),
('device_repair_report','uq_report_source_return','UNIQUE'),
('device_repair_report','ck_report_status','CHECK'),
('device_repair_report','ck_report_close','CHECK'),
('device_repair_record','uq_repair_record_report','UNIQUE'),
('device_repair_record','ck_repair_record_result','CHECK'),
('device_repair_record','ck_repair_cost','CHECK'),
('consumable','uq_consumable_code','UNIQUE'),
('consumable','ck_consumable_stock','CHECK'),
('consumable','ck_consumable_threshold','CHECK'),
('consumable','ck_consumable_enabled','CHECK'),
('consumable_apply','uq_ca_no','UNIQUE'),
('consumable_apply','ck_consumable_apply_status','CHECK'),
('consumable_apply_item','uq_cai_header','UNIQUE'),
('consumable_apply_item','ck_cai_quantity','CHECK'),
('consumable_apply_item','ck_cai_approved','CHECK'),
('stock_in_order','uq_in_no','UNIQUE'),
('stock_in_order_item','uq_ini_header','UNIQUE'),
('stock_in_order_item','ck_ini_quantity','CHECK'),
('stock_issue_order','uq_issue_no','UNIQUE'),
('stock_issue_order','uq_issue_apply','UNIQUE'),
('stock_issue_order_item','uq_issi_header','UNIQUE'),
('stock_issue_order_item','uq_issi_apply_item','UNIQUE'),
('stock_issue_order_item','ck_issi_quantity','CHECK'),
('stock_record','uq_stock_in','UNIQUE'),
('stock_record','uq_stock_issue','UNIQUE'),
('stock_record','ck_stock_source_xor','CHECK'),
('stock_record','ck_stock_direction_enum','CHECK'),
('stock_record','ck_stock_direction','CHECK'),
('stock_record','ck_stock_balance','CHECK'),
('audit_record','uq_audit_device','UNIQUE'),
('audit_record','uq_audit_consumable','UNIQUE'),
('audit_record','ck_audit_target_xor','CHECK'),
('audit_record','ck_audit_decision','CHECK'),
('ledger_entry','uq_ledger_device','UNIQUE'),
('ledger_entry','uq_ledger_consumable','UNIQUE'),
('ledger_entry','ck_ledger_target_xor','CHECK'),
('sys_session','uq_session_hash','UNIQUE'),
('sys_session','ck_session_expiry','CHECK'),
('sys_session','ck_session_revoke','CHECK'),
('sys_request_token','uq_request_identity','UNIQUE'),
('sys_request_token','ck_request_state','CHECK'),
('sys_request_token','ck_request_result','CHECK'),
('sys_request_token','ck_request_expiry','CHECK'),
('sys_user','fk_user_lab','FOREIGN KEY'),
('sys_lab','fk_lab_responsible','FOREIGN KEY'),
('sys_device_category','fk_sys_device_category_creator','FOREIGN KEY'),
('sys_consumable_category','fk_sys_consumable_category_creator','FOREIGN KEY'),
('sys_device_model','fk_model_category','FOREIGN KEY'),
('sys_device_model','fk_model_creator','FOREIGN KEY'),
('asset_device','fk_device_lab','FOREIGN KEY'),
('asset_device','fk_device_model','FOREIGN KEY'),
('asset_device','fk_device_creator','FOREIGN KEY'),
('device_apply','fk_da_applicant','FOREIGN KEY'),
('device_apply','fk_da_lab','FOREIGN KEY'),
('device_apply_item','fk_dai_header','FOREIGN KEY'),
('device_apply_item','fk_dai_device','FOREIGN KEY'),
('asset_borrow','fk_borrow_item_device','FOREIGN KEY'),
('asset_borrow','fk_borrow_device','FOREIGN KEY'),
('asset_borrow','fk_borrow_borrower','FOREIGN KEY'),
('asset_borrow','fk_borrow_operator','FOREIGN KEY'),
('device_return','fk_return_borrow','FOREIGN KEY'),
('device_return','fk_return_submitter','FOREIGN KEY'),
('device_return','fk_return_confirmer','FOREIGN KEY'),
('device_repair_report','fk_report_device','FOREIGN KEY'),
('device_repair_report','fk_report_lab','FOREIGN KEY'),
('device_repair_report','fk_report_reporter','FOREIGN KEY'),
('device_repair_report','fk_report_return','FOREIGN KEY'),
('device_repair_record','fk_repair_record_report','FOREIGN KEY'),
('device_repair_record','fk_repair_record_handler','FOREIGN KEY'),
('consumable','fk_consumable_lab','FOREIGN KEY'),
('consumable','fk_consumable_category','FOREIGN KEY'),
('consumable','fk_consumable_creator','FOREIGN KEY'),
('consumable_apply','fk_ca_applicant','FOREIGN KEY'),
('consumable_apply','fk_ca_lab','FOREIGN KEY'),
('consumable_apply_item','fk_cai_header','FOREIGN KEY'),
('consumable_apply_item','fk_cai_material','FOREIGN KEY'),
('stock_in_order','fk_in_lab','FOREIGN KEY'),
('stock_in_order','fk_in_poster','FOREIGN KEY'),
('stock_in_order_item','fk_ini_header','FOREIGN KEY'),
('stock_in_order_item','fk_ini_material','FOREIGN KEY'),
('stock_issue_order','fk_issue_apply','FOREIGN KEY'),
('stock_issue_order','fk_issue_lab','FOREIGN KEY'),
('stock_issue_order','fk_issue_recipient','FOREIGN KEY'),
('stock_issue_order','fk_issue_operator','FOREIGN KEY'),
('stock_issue_order_item','fk_issi_header','FOREIGN KEY'),
('stock_issue_order_item','fk_issi_apply_item','FOREIGN KEY'),
('stock_issue_order_item','fk_issi_material','FOREIGN KEY'),
('stock_record','fk_stock_material','FOREIGN KEY'),
('stock_record','fk_stock_in','FOREIGN KEY'),
('stock_record','fk_stock_issue','FOREIGN KEY'),
('stock_record','fk_stock_operator','FOREIGN KEY'),
('audit_record','fk_audit_device','FOREIGN KEY'),
('audit_record','fk_audit_consumable','FOREIGN KEY'),
('audit_record','fk_audit_reviewer','FOREIGN KEY'),
('ledger_entry','fk_ledger_device','FOREIGN KEY'),
('ledger_entry','fk_ledger_consumable','FOREIGN KEY'),
('ledger_entry','fk_ledger_responsible','FOREIGN KEY'),
('ledger_entry','fk_ledger_maintainer','FOREIGN KEY'),
('sys_session','fk_session_user','FOREIGN KEY'),
('sys_request_token','fk_request_user','FOREIGN KEY'),
('biz_log','fk_log_actor','FOREIGN KEY');

SELECT '=== 1. 索引核对：应有 / 实有 / 缺失 ===' AS section;
SELECT (SELECT COUNT(*) FROM s06_expected_index) AS expected_index,
       (SELECT COUNT(DISTINCT CONCAT(table_name,'.',index_name)) FROM information_schema.statistics
         WHERE table_schema=DATABASE() AND index_name<>'PRIMARY') AS actual_index;

SELECT '缺失索引（应无输出）' AS check_name;
SELECT e.table_name, e.key_name, e.kind
FROM s06_expected_index e
LEFT JOIN information_schema.statistics s
  ON s.table_schema=DATABASE() AND s.table_name=e.table_name AND s.index_name=e.key_name
WHERE s.index_name IS NULL
ORDER BY e.table_name, e.key_name;

SELECT '=== 2. 约束核对：应有 / 实有 / 缺失 ===' AS section;
SELECT (SELECT COUNT(*) FROM s06_expected_constraint) AS expected_constraint,
       (SELECT COUNT(*) FROM information_schema.table_constraints
         WHERE constraint_schema=DATABASE() AND constraint_type<>'PRIMARY KEY') AS actual_constraint;

SELECT '缺失约束（应无输出）' AS check_name;
SELECT e.table_name, e.constraint_name, e.kind
FROM s06_expected_constraint e
LEFT JOIN information_schema.table_constraints c
  ON c.constraint_schema=DATABASE() AND c.table_name=e.table_name AND c.constraint_name=e.constraint_name
WHERE c.constraint_name IS NULL
ORDER BY e.table_name, e.constraint_name;

SELECT '=== 3. 复合外键引用目标（S06 专项）===' AS section;
SELECT rc.constraint_name, rc.table_name, rc.referenced_table_name, rc.update_rule, rc.delete_rule
FROM information_schema.referential_constraints rc
WHERE rc.constraint_schema=DATABASE() AND rc.constraint_name IN ('fk_borrow_item_device','fk_user_lab','fk_session_user','fk_ledger_device','fk_ledger_consumable')
ORDER BY rc.constraint_name;

SELECT '=== 4. 表数 ===' AS section;
SELECT COUNT(*) AS table_count FROM information_schema.tables WHERE table_schema=DATABASE();