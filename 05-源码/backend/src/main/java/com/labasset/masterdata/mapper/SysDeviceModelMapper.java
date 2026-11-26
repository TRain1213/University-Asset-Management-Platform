package com.labasset.masterdata.mapper;

import com.labasset.masterdata.entity.SysDeviceModel;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * sys_device_model（E05 设备型号）的持久化入口（S04）。
 *
 * deviceCategoryId 的合法性由外键 fk_model_category 兜底，Mapper 不做先查再插。
 */
@Mapper
public interface SysDeviceModelMapper {

    String COLUMNS = "id, model_code, name, device_category_id, manufacturer, specification, enabled, created_by, created_at, updated_at";

    @Insert("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
            + "VALUES (#{modelCode}, #{name}, #{deviceCategoryId}, #{manufacturer}, #{specification}, COALESCE(#{enabled}, 1), #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(SysDeviceModel model);

    @Select("SELECT " + COLUMNS + " FROM sys_device_model WHERE id = #{id}")
    SysDeviceModel selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM sys_device_model WHERE model_code = #{modelCode}")
    SysDeviceModel selectByCode(String modelCode);

    @Select("SELECT COUNT(*) FROM sys_device_model WHERE model_code = #{modelCode}")
    int countByCode(String modelCode);

    @Select("<script>SELECT " + COLUMNS + " FROM sys_device_model"
            + "<where>"
            + "<if test='q != null'> AND (model_code LIKE CONCAT('%', #{q}, '%') OR name LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='categoryId != null'> AND device_category_id = #{categoryId}</if>"
            + "<if test='enabled != null'> AND enabled = #{enabled}</if>"
            + "</where> ORDER BY created_at DESC, id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<SysDeviceModel> search(@Param("q") String q, @Param("categoryId") Long categoryId,
                                @Param("enabled") Integer enabled,
                                @Param("offset") int offset, @Param("size") int size);

    @Select("<script>SELECT COUNT(*) FROM sys_device_model"
            + "<where>"
            + "<if test='q != null'> AND (model_code LIKE CONCAT('%', #{q}, '%') OR name LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='categoryId != null'> AND device_category_id = #{categoryId}</if>"
            + "<if test='enabled != null'> AND enabled = #{enabled}</if>"
            + "</where></script>")
    long countSearch(@Param("q") String q, @Param("categoryId") Long categoryId, @Param("enabled") Integer enabled);

    /** 类别下挂了多少型号（S16 删除提示要用数量）。 */
    @Select("SELECT COUNT(*) FROM sys_device_model WHERE device_category_id = #{deviceCategoryId}")
    int countByCategory(Long deviceCategoryId);

    @Select("SELECT " + COLUMNS + " FROM sys_device_model WHERE id = #{id} FOR UPDATE")
    SysDeviceModel selectByIdForUpdate(Long id);

    @Update("UPDATE sys_device_model SET device_category_id = #{categoryId}, name = #{name}, "
            + "manufacturer = #{manufacturer}, specification = #{specification}, "
            + "updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateFields(@Param("id") Long id, @Param("categoryId") Long categoryId, @Param("name") String name,
                     @Param("manufacturer") String manufacturer, @Param("specification") String specification);

    @Update("UPDATE sys_device_model SET enabled = #{enabled}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateEnabled(@Param("id") Long id, @Param("enabled") int enabled);

    @Delete("DELETE FROM sys_device_model WHERE id = #{id}")
    int deleteById(Long id);

    /** 下拉候选：型号本身启用，且所属设备类别也启用。 */
    @Select("<script>SELECT m.id, m.model_code, m.name, m.device_category_id, m.manufacturer, m.specification,"
            + " m.enabled, m.created_by, m.created_at, m.updated_at"
            + " FROM sys_device_model m JOIN sys_device_category c ON c.id = m.device_category_id"
            + "<where> m.enabled = 1 AND c.enabled = 1"
            + "<if test='q != null'> AND (m.name LIKE CONCAT('%', #{q}, '%') OR m.model_code LIKE CONCAT('%', #{q}, '%'))</if>"
            + "</where> ORDER BY m.created_at DESC, m.id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<SysDeviceModel> selectOptions(@Param("q") String q, @Param("offset") int offset, @Param("size") int size);

    @Select("<script>SELECT COUNT(*) FROM sys_device_model m JOIN sys_device_category c ON c.id = m.device_category_id"
            + "<where> m.enabled = 1 AND c.enabled = 1"
            + "<if test='q != null'> AND (m.name LIKE CONCAT('%', #{q}, '%') OR m.model_code LIKE CONCAT('%', #{q}, '%'))</if>"
            + "</where></script>")
    long countOptions(@Param("q") String q);

}