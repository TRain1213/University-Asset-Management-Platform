package com.labasset.masterdata.mapper;

import com.labasset.masterdata.entity.SysConsumableCategory;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * sys_consumable_category（E04 耗材类别）的持久化入口（S04）。
 */
@Mapper
public interface SysConsumableCategoryMapper {

    String COLUMNS = "id, category_code, name, enabled, remark, created_by, created_at, updated_at";

    @Insert("INSERT INTO sys_consumable_category (category_code, name, enabled, remark, created_by) "
            + "VALUES (#{categoryCode}, #{name}, COALESCE(#{enabled}, 1), #{remark}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(SysConsumableCategory category);

    @Select("SELECT " + COLUMNS + " FROM sys_consumable_category WHERE id = #{id}")
    SysConsumableCategory selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM sys_consumable_category WHERE category_code = #{categoryCode}")
    SysConsumableCategory selectByCode(String categoryCode);

    @Select("SELECT COUNT(*) FROM sys_consumable_category WHERE category_code = #{categoryCode}")
    int countByCode(String categoryCode);

    @Select("<script>SELECT " + COLUMNS + " FROM sys_consumable_category"
            + "<where>"
            + "<if test='q != null'> AND (category_code LIKE CONCAT('%', #{q}, '%') OR name LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='enabled != null'> AND enabled = #{enabled}</if>"
            + "</where> ORDER BY created_at DESC, id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<SysConsumableCategory> search(@Param("q") String q, @Param("enabled") Integer enabled,
                                   @Param("offset") int offset, @Param("size") int size);

    @Select("<script>SELECT COUNT(*) FROM sys_consumable_category"
            + "<where>"
            + "<if test='q != null'> AND (category_code LIKE CONCAT('%', #{q}, '%') OR name LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='enabled != null'> AND enabled = #{enabled}</if>"
            + "</where></script>")
    long countSearch(@Param("q") String q, @Param("enabled") Integer enabled);

    @Select("SELECT " + COLUMNS + " FROM sys_consumable_category WHERE name = #{name}")
    SysConsumableCategory selectByName(String name);

    @Select("SELECT " + COLUMNS + " FROM sys_consumable_category WHERE id = #{id} FOR UPDATE")
    SysConsumableCategory selectByIdForUpdate(Long id);

    @Update("UPDATE sys_consumable_category SET name = #{name}, remark = #{remark}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateFields(@Param("id") Long id, @Param("name") String name, @Param("remark") String remark);

    @Update("UPDATE sys_consumable_category SET enabled = #{enabled}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateEnabled(@Param("id") Long id, @Param("enabled") int enabled);

    @Delete("DELETE FROM sys_consumable_category WHERE id = #{id}")
    int deleteById(Long id);

}