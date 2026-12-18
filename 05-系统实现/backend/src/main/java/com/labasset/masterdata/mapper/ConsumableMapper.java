package com.labasset.masterdata.mapper;

import com.labasset.masterdata.entity.Consumable;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * consumable（E13 耗材品目）的持久化入口（S04）。
 *
 * stock 是唯一本体余额，只由入库/发放事务修改；本接口只负责登记初始值，不提供加减库存的方法。
 */
@Mapper
public interface ConsumableMapper {

    String COLUMNS = "id, item_code, name, lab_id, consumable_category_id, specification, unit, stock, warning_threshold, enabled, remark, created_by, created_at, updated_at";

    @Insert("INSERT INTO consumable (item_code, name, lab_id, consumable_category_id, specification, unit, stock, warning_threshold, enabled, remark, created_by) "
            + "VALUES (#{itemCode}, #{name}, #{labId}, #{consumableCategoryId}, #{specification}, #{unit}, "
            + "COALESCE(#{stock}, 0), COALESCE(#{warningThreshold}, 0), COALESCE(#{enabled}, 1), #{remark}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(Consumable consumable);

    @Select("SELECT " + COLUMNS + " FROM consumable WHERE id = #{id}")
    Consumable selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM consumable WHERE item_code = #{itemCode}")
    Consumable selectByItemCode(String itemCode);

    @Select("SELECT COUNT(*) FROM consumable WHERE consumable_category_id = #{categoryId}")
    int countByCategory(Long categoryId);

    @Select("SELECT COUNT(*) FROM consumable WHERE item_code = #{itemCode}")
    int countByItemCode(String itemCode);

    /** S32：资料维护要锁品目行（与申请/入库/发放共用同一把锁）。 */
    @Select("SELECT " + COLUMNS + " FROM consumable WHERE id = #{id} FOR UPDATE")
    Consumable selectByIdForUpdate(@Param("id") long id);

    /** S32：只改资料字段，不接收 stock/lab_id/item_code。 */
    @Update("UPDATE consumable SET name = #{name}, specification = #{specification}, unit = #{unit}, "
            + "consumable_category_id = #{consumableCategoryId}, warning_threshold = #{warningThreshold}, "
            + "enabled = #{enabled}, remark = #{remark}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateFields(@Param("id") long id,
                     @Param("name") String name,
                     @Param("specification") String specification,
                     @Param("unit") String unit,
                     @Param("consumableCategoryId") long consumableCategoryId,
                     @Param("warningThreshold") long warningThreshold,
                     @Param("enabled") int enabled,
                     @Param("remark") String remark);

    @Delete("DELETE FROM consumable WHERE id = #{id}")
    int deleteById(@Param("id") long id);
    /**
     * 条件扣减库存（发放事务调用）：在 WHERE 子句校验 stock >= quantity 并返回影响行数，
     * 避免先查后无条件覆写导致负库存或并发超发。
     */
    @Update("UPDATE consumable SET stock = stock - #{quantity}, updated_at = CURRENT_TIMESTAMP(6) "
            + "WHERE id = #{id} AND stock >= #{quantity}")
    int deductStock(@Param("id") long id, @Param("quantity") long quantity);

    /** 条件增加库存（入库事务调用）：原子累加并返回影响行数。 */
    @Update("UPDATE consumable SET stock = stock + #{quantity}, updated_at = CURRENT_TIMESTAMP(6) WHERE id = #{id}")
    int addStock(@Param("id") long id, @Param("quantity") long quantity);

    /** 兼容保留：直接写入库存余额。 */
    @Update("UPDATE consumable SET stock = #{stock}, updated_at = CURRENT_TIMESTAMP(6) WHERE id = #{id}")
    int updateStock(@Param("id") long id, @Param("stock") long stock);
}