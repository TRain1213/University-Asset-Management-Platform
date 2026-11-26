package com.labasset.consumable;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 耗材目录的读模型（S32）。
 *
 * <p>{@code unit_locked} 与「业务历史条数」都在 SQL 里按事实算：
 * 申请明细（consumable_apply_item）、入库明细（stock_in_order_item）、发放明细（stock_issue_order_item）、
 * 流水（stock_record）。档案自动建的台账不算历史——契约明说「自动台账不单独冻结」。
 */
@Mapper
public interface ConsumableReadMapper {

    String BASE = " FROM consumable c "
            + "JOIN sys_lab l ON l.id = c.lab_id "
            + "JOIN sys_consumable_category cc ON cc.id = c.consumable_category_id ";

    String DERIVED = "SELECT c.id AS id, c.item_code AS item_code, c.name AS name, "
            + "c.lab_id AS lab_id, l.name AS lab_name, "
            + "c.consumable_category_id AS consumable_category_id, cc.name AS category_name, "
            + "c.specification AS specification, c.unit AS unit, c.stock AS stock, "
            + "c.warning_threshold AS warning_threshold, c.enabled AS enabled, c.remark AS remark, "
            + "c.created_at AS created_at, c.updated_at AS updated_at, "
            + "(EXISTS (SELECT 1 FROM consumable_apply_item i WHERE i.consumable_id = c.id) "
            + " OR EXISTS (SELECT 1 FROM stock_in_order_item si WHERE si.consumable_id = c.id) "
            + " OR EXISTS (SELECT 1 FROM stock_issue_order_item so WHERE so.consumable_id = c.id)) AS unit_locked "
            + BASE;

    String FILTER = "<where>"
            + "<if test='scopeLabId != null'>AND c.lab_id = #{scopeLabId} </if>"
            + "<if test='userVisibleOnly'>AND c.enabled = 1 AND l.enabled = 1 </if>"
            + "<if test='keyword != null'>"
            + "AND (c.item_code LIKE CONCAT('%', #{keyword}, '%') "
            + "OR c.name LIKE CONCAT('%', #{keyword}, '%') "
            + "OR c.specification LIKE CONCAT('%', #{keyword}, '%')) </if>"
            + "<if test='labId != null'>AND c.lab_id = #{labId} </if>"
            + "<if test='consumableId != null'>AND c.id = #{consumableId} </if>"
            + "<if test='categoryId != null'>AND c.consumable_category_id = #{categoryId} </if>"
            + "<if test='warningLow != null and warningLow'>AND c.stock &lt; c.warning_threshold </if>"
            + "<if test='warningLow != null and !warningLow'>AND c.stock &gt;= c.warning_threshold </if>"
            + "<if test='enabled != null'>AND c.enabled = #{enabled} </if>"
            + "</where>";
    String SEARCH_SQL = "<script>" + DERIVED + FILTER + " ORDER BY c.created_at DESC, c.id DESC LIMIT #{offset}, #{size}</script>";

    String COUNT_SQL = "<script>SELECT COUNT(*)" + BASE + FILTER + "</script>";

    @Select(SEARCH_SQL)
    List<ConsumableRow> search(@Param("scopeLabId") Long scopeLabId,
                               @Param("userVisibleOnly") boolean userVisibleOnly,
                               @Param("keyword") String keyword,
                               @Param("labId") Long labId,
                               @Param("consumableId") Long consumableId,
                               @Param("categoryId") Long categoryId,
                               @Param("warningLow") Boolean warningLow,
                               @Param("enabled") Integer enabled,
                               @Param("offset") int offset,
                               @Param("size") int size);

    @Select(COUNT_SQL)
    long countSearch(@Param("scopeLabId") Long scopeLabId,
                     @Param("userVisibleOnly") boolean userVisibleOnly,
                     @Param("keyword") String keyword,
                     @Param("labId") Long labId,
                     @Param("consumableId") Long consumableId,
                     @Param("categoryId") Long categoryId,
                     @Param("warningLow") Boolean warningLow,
                     @Param("enabled") Integer enabled);

    String FIND_SQL = "<script>" + DERIVED + " WHERE c.id = #{id}"
            + "<if test='scopeLabId != null'> AND c.lab_id = #{scopeLabId}</if>"
            + "<if test='userVisibleOnly'> AND c.enabled = 1 AND l.enabled = 1</if>"
            + "</script>";

    @Select(FIND_SQL)
    ConsumableRow find(@Param("id") long id,
                       @Param("scopeLabId") Long scopeLabId,
                       @Param("userVisibleOnly") boolean userVisibleOnly);

    /** 申请明细 + 入库 + 发放 + 流水，任一非零即「有业务历史」。 */
    @Select("SELECT (SELECT COUNT(*) FROM consumable_apply_item i WHERE i.consumable_id = #{consumableId}) "
            + "+ (SELECT COUNT(*) FROM stock_in_order_item si WHERE si.consumable_id = #{consumableId}) "
            + "+ (SELECT COUNT(*) FROM stock_issue_order_item so WHERE so.consumable_id = #{consumableId}) "
            + "+ (SELECT COUNT(*) FROM stock_record sr WHERE sr.consumable_id = #{consumableId})")
    long countBusinessHistory(@Param("consumableId") long consumableId);

    /** 只数「申请/入库/发放」三处事实：单位锁定口径与之相同，规格与类别冻结也用它。 */
    @Select("SELECT (SELECT COUNT(*) FROM consumable_apply_item i WHERE i.consumable_id = #{consumableId}) "
            + "+ (SELECT COUNT(*) FROM stock_in_order_item si WHERE si.consumable_id = #{consumableId}) "
            + "+ (SELECT COUNT(*) FROM stock_issue_order_item so WHERE so.consumable_id = #{consumableId})")
    long countDocumentFacts(@Param("consumableId") long consumableId);
}