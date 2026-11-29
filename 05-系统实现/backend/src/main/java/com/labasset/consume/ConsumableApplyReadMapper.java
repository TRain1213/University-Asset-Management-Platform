package com.labasset.consume;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 耗材申请读模型（S34）。
 *
 * <p>一行 = 申请单 + 唯一明细 + 可选审核记录 + 可选发放单。审核/执行/进度都在 SQL 里派生，
 * 保证列表筛选与详情命中数自洽；Java 侧只做契约投影。
 */
@Mapper
public interface ConsumableApplyReadMapper {

    String BASE = "SELECT a.id AS id, a.apply_no AS apply_no, a.applicant_id AS applicant_id, "
            + "COALESCE(a.applicant_name_snapshot, u.display_name) AS applicant_name, "
            + "a.lab_id AS lab_id, a.lab_name_snapshot AS lab_name, a.purpose AS purpose, a.status AS status, "
            + "a.submitted_at AS submitted_at, a.created_at AS created_at, "
            + "i.id AS item_id, i.consumable_id AS item_consumable_id, c.item_code AS item_code, "
            + "i.consumable_name_snapshot AS item_name, i.specification_snapshot AS item_specification, "
            + "i.unit_snapshot AS item_unit, c.consumable_category_id AS item_category_id, "
            + "i.category_name_snapshot AS item_category_name, "
            + "i.applied_quantity AS applied_quantity, i.approved_quantity AS approved_quantity, "
            + "ar.id AS audit_id, ar.decision AS audit_decision, ar.reason AS audit_opinion, "
            + "ar.reviewer_id AS audit_reviewer_id, ru.display_name AS audit_reviewer_name, "
            + "ar.reviewed_at AS audit_reviewed_at, "
            + "o.id AS issue_order_id, o.issued_at AS issued_at "
            + "FROM consumable_apply a "
            + "JOIN sys_user u ON u.id = a.applicant_id "
            + "JOIN consumable_apply_item i ON i.consumable_apply_id = a.id "
            + "JOIN consumable c ON c.id = i.consumable_id "
            + "LEFT JOIN audit_record ar ON ar.consumable_apply_id = a.id "
            + "LEFT JOIN sys_user ru ON ru.id = ar.reviewer_id "
            + "LEFT JOIN stock_issue_order o ON o.consumable_apply_id = a.id ";

    String WRAPPED = "SELECT t.*, "
            + "CASE WHEN t.issue_order_id IS NULL THEN 'NOT_ISSUED' ELSE 'ISSUED' END AS execution_status, "
            + "CASE WHEN t.status = 'PENDING' THEN 'WAIT_REVIEW' "
            + "WHEN t.status = 'REJECTED' THEN 'REJECTED' "
            + "WHEN t.issue_order_id IS NULL THEN 'WAIT_ISSUE' "
            + "ELSE 'ISSUED' END AS progress "
            + "FROM (" + BASE + ") t ";

    String FILTER = "<where> "
            + "<if test='scopeApplicantId != null'> AND t.applicant_id = #{scopeApplicantId} </if>"
            + "<if test='scopeLabId != null'> AND t.lab_id = #{scopeLabId} </if>"
            + "<if test='keyword != null'> AND t.apply_no LIKE CONCAT('%', #{keyword}, '%') </if>"
            + "<if test='labId != null'> AND t.lab_id = #{labId} </if>"
            + "<if test='reviewStatus != null'> AND t.status = #{reviewStatus} </if>"
            + "<if test='executionStatus != null'> AND (CASE WHEN t.issue_order_id IS NULL THEN 'NOT_ISSUED' ELSE 'ISSUED' END) = #{executionStatus} </if>"
            + "<if test='progress != null'> AND (CASE WHEN t.status = 'PENDING' THEN 'WAIT_REVIEW' "
            + "WHEN t.status = 'REJECTED' THEN 'REJECTED' "
            + "WHEN t.issue_order_id IS NULL THEN 'WAIT_ISSUE' ELSE 'ISSUED' END) = #{progress} </if>"
            + "</where> ";

    @Select("<script>" + WRAPPED + FILTER
            + "ORDER BY t.created_at DESC, t.id DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    List<ConsumableApplyRow> search(ConsumableApplyQuery query);

    @Select("<script>SELECT COUNT(*) FROM (" + WRAPPED + FILTER + ") x</script>")
    long count(ConsumableApplyQuery query);

    @Select(WRAPPED + "WHERE t.id = #{id}")
    ConsumableApplyRow find(@Param("id") long id);
}