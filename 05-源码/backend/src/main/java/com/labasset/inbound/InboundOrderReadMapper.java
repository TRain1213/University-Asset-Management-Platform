package com.labasset.inbound;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 入库单读模型（S33）。
 *
 * <p>本版一单一明细，所以头与明细在同一个投影里；品目编码与类别 ID 取当前主数据（受历史引用保护，
 * 不会变），名称/规格/单位/类别名取明细快照。用 <script> 包动态 where，避免拼串时丢空格。
 */
@Mapper
public interface InboundOrderReadMapper {

    String BASE = "SELECT o.id, o.order_no, o.lab_id, o.lab_name_snapshot, o.posted_at, o.source_note, "
            + "o.remark, o.created_at, o.posted_by AS operator_id, u.display_name AS operator_name, "
            + "i.id AS item_id, i.consumable_id, i.quantity, i.consumable_name_snapshot AS consumable_name, "
            + "i.specification_snapshot AS specification, i.unit_snapshot AS unit, "
            + "i.category_name_snapshot AS category_name_snapshot, c.item_code, "
            + "c.consumable_category_id AS category_id "
            + "FROM stock_in_order o "
            + "JOIN stock_in_order_item i ON i.stock_in_order_id = o.id "
            + "JOIN consumable c ON c.id = i.consumable_id "
            + "LEFT JOIN sys_user u ON u.id = o.posted_by ";

    @Select("<script>" + BASE
            + "<where>"
            + "  <if test='scopeLabId != null'> AND o.lab_id = #{scopeLabId} </if>"
            + "  <if test='labId != null'> AND o.lab_id = #{labId} </if>"
            + "  <if test='keyword != null'> AND o.order_no LIKE CONCAT('%', #{keyword}, '%') </if>"
            + "</where>"
            + " ORDER BY o.posted_at DESC, o.id DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    List<InboundOrderRow> search(@Param("scopeLabId") Long scopeLabId,
                                 @Param("labId") Long labId,
                                 @Param("keyword") String keyword,
                                 @Param("offset") int offset,
                                 @Param("size") int size);

    @Select("<script>SELECT COUNT(*) FROM stock_in_order o "
            + "<where>"
            + "  <if test='scopeLabId != null'> AND o.lab_id = #{scopeLabId} </if>"
            + "  <if test='labId != null'> AND o.lab_id = #{labId} </if>"
            + "  <if test='keyword != null'> AND o.order_no LIKE CONCAT('%', #{keyword}, '%') </if>"
            + "</where>"
            + "</script>")
    long countSearch(@Param("scopeLabId") Long scopeLabId,
                     @Param("labId") Long labId,
                     @Param("keyword") String keyword);

    @Select("<script>" + BASE
            + "WHERE o.id = #{orderId}"
            + "  <if test='scopeLabId != null'> AND o.lab_id = #{scopeLabId} </if>"
            + "</script>")
    InboundOrderRow find(@Param("orderId") long orderId,
                         @Param("scopeLabId") Long scopeLabId);

    @Select("SELECT COUNT(*) FROM stock_in_order WHERE order_no LIKE CONCAT(#{prefix}, '%')")
    long countByPrefix(@Param("prefix") String prefix);
}