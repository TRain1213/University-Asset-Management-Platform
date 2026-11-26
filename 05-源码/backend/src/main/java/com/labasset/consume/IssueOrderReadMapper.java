package com.labasset.consume;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 发放单读模型（S35）：一单一行明细，明细里的品目快照取 E19 快照列。
 */
@Mapper
public interface IssueOrderReadMapper {

    String BASE = "SELECT o.id AS id, o.order_no AS order_no, o.consumable_apply_id AS apply_id, "
            + "a.apply_no AS apply_no, o.lab_id AS lab_id, o.lab_name_snapshot AS lab_name, "
            + "o.issued_at AS issued_at, o.created_at AS created_at, o.remark AS remark, "
            + "o.recipient_id AS recipient_id, o.recipient_name_snapshot AS recipient_name, "
            + "o.issued_by AS issuer_id, ui.display_name AS issuer_name, "
            + "i.id AS item_id, i.consumable_apply_item_id AS apply_item_id, i.consumable_id AS consumable_id, "
            + "c.item_code AS consumable_code, i.consumable_name_snapshot AS consumable_name, "
            + "i.specification_snapshot AS consumable_specification, i.unit_snapshot AS consumable_unit, "
            + "c.consumable_category_id AS consumable_category_id, i.category_name_snapshot AS consumable_category_name, "
            + "i.quantity AS quantity, a.purpose AS purpose, "
            + "sr.stock_before AS before_stock, sr.stock_after AS after_stock "
            + "FROM stock_issue_order o "
            + "JOIN consumable_apply a ON a.id = o.consumable_apply_id "
            + "JOIN stock_issue_order_item i ON i.stock_issue_order_id = o.id "
            + "JOIN consumable c ON c.id = i.consumable_id "
            + "JOIN sys_user ui ON ui.id = o.issued_by "
            + "LEFT JOIN stock_record sr ON sr.stock_issue_order_item_id = i.id ";

    String FILTER = "<where> "
            + "<if test='scopeApplicantId != null'> AND a.applicant_id = #{scopeApplicantId} </if>"
            + "<if test='scopeLabId != null'> AND o.lab_id = #{scopeLabId} </if>"
            + "<if test='keyword != null'> AND (o.order_no LIKE CONCAT('%', #{keyword}, '%') "
            + "OR a.apply_no LIKE CONCAT('%', #{keyword}, '%')) </if>"
            + "<if test='labId != null'> AND o.lab_id = #{labId} </if>"
            + "<if test='consumableId != null'> AND i.consumable_id = #{consumableId} </if>"
            + "</where> ";

    @Select("<script>" + BASE + FILTER
            + "ORDER BY o.created_at DESC, o.id DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    List<IssueOrderRow> search(IssueOrderQuery query);

    @Select("<script>SELECT COUNT(*) FROM (" + BASE + FILTER + ") x</script>")
    long count(IssueOrderQuery query);

    /** 完整筛选范围内的数量合计（P21 的 quantitySum）：只按品目分组时才有意义。 */
    @Select("<script>SELECT COALESCE(SUM(x.quantity), 0) FROM (" + BASE + FILTER + ") x</script>")
    long sumQuantity(IssueOrderQuery query);

    @Select(BASE + "WHERE o.id = #{id}")
    IssueOrderRow find(@Param("id") long id);

    @Select(BASE + "WHERE o.consumable_apply_id = #{applyId}")
    IssueOrderRow findByApplyId(@Param("applyId") long applyId);
}