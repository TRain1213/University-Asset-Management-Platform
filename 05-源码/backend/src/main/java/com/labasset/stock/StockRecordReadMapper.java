package com.labasset.stock;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存流水读模型（S33 起用，API-084）。
 *
 * <p>实验室身份从来源头取（入库单或发放单），名称/规格/单位/类别名取来源明细快照；
 * 品目编码与类别 ID 取当前主数据。区间左闭右开，按 eventAt DESC, id DESC 排序。
 */
@Mapper
public interface StockRecordReadMapper {

    String BASE = "SELECT sr.id, COALESCE(o.lab_id, io.lab_id) AS lab_id, l.name AS lab_name, "
            + "sr.consumable_id, c.item_code, c.consumable_category_id AS category_id, "
            + "COALESCE(i.consumable_name_snapshot, ii.consumable_name_snapshot) AS consumable_name, "
            + "COALESCE(i.specification_snapshot, ii.specification_snapshot) AS specification, "
            + "COALESCE(i.unit_snapshot, ii.unit_snapshot) AS unit, "
            + "COALESCE(i.category_name_snapshot, ii.category_name_snapshot) AS category_name, "
            + "sr.direction, sr.quantity_delta, sr.stock_before, sr.stock_after, "
            + "sr.stock_in_order_item_id AS inbound_item_id, sr.stock_issue_order_item_id AS issue_item_id, "
            + "sr.operated_by AS operator_id, u.display_name AS operator_name, sr.occurred_at "
            + "FROM stock_record sr "
            + "JOIN consumable c ON c.id = sr.consumable_id "
            + "LEFT JOIN stock_in_order_item i ON i.id = sr.stock_in_order_item_id "
            + "LEFT JOIN stock_in_order o ON o.id = i.stock_in_order_id "
            + "LEFT JOIN stock_issue_order_item ii ON ii.id = sr.stock_issue_order_item_id "
            + "LEFT JOIN stock_issue_order io ON io.id = ii.stock_issue_order_id "
            + "LEFT JOIN sys_lab l ON l.id = COALESCE(o.lab_id, io.lab_id) "
            + "LEFT JOIN sys_user u ON u.id = sr.operated_by ";

    String FILTER = "<where>"
            + "  <if test='scopeLabId != null'> AND COALESCE(o.lab_id, io.lab_id) = #{scopeLabId} </if>"
            + "  <if test='labId != null'> AND COALESCE(o.lab_id, io.lab_id) = #{labId} </if>"
            + "  <if test='consumableId != null'> AND sr.consumable_id = #{consumableId} </if>"
            + "  <if test='direction != null'> AND sr.direction = #{direction} </if>"
            + "  <if test='keyword != null'> AND (c.item_code LIKE CONCAT('%', #{keyword}, '%') "
            + "       OR COALESCE(i.consumable_name_snapshot, ii.consumable_name_snapshot) LIKE CONCAT('%', #{keyword}, '%')) </if>"
            + "  AND sr.occurred_at &gt;= #{from} AND sr.occurred_at &lt; #{to}"
            + "</where>";

    @Select("<script>" + BASE + FILTER
            + " ORDER BY sr.occurred_at DESC, sr.id DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    List<StockRecordRow> search(@Param("scopeLabId") Long scopeLabId,
                                @Param("labId") Long labId,
                                @Param("consumableId") Long consumableId,
                                @Param("direction") String direction,
                                @Param("keyword") String keyword,
                                @Param("from") LocalDateTime from,
                                @Param("to") LocalDateTime to,
                                @Param("offset") int offset,
                                @Param("size") int size);

    @Select("<script>SELECT COUNT(*) FROM stock_record sr "
            + "JOIN consumable c ON c.id = sr.consumable_id "
            + "LEFT JOIN stock_in_order_item i ON i.id = sr.stock_in_order_item_id "
            + "LEFT JOIN stock_in_order o ON o.id = i.stock_in_order_id "
            + "LEFT JOIN stock_issue_order_item ii ON ii.id = sr.stock_issue_order_item_id "
            + "LEFT JOIN stock_issue_order io ON io.id = ii.stock_issue_order_id "
            + FILTER
            + "</script>")
    long countSearch(@Param("scopeLabId") Long scopeLabId,
                     @Param("labId") Long labId,
                     @Param("consumableId") Long consumableId,
                     @Param("direction") String direction,
                     @Param("keyword") String keyword,
                     @Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to);
}