package com.labasset.account.mapper;

import com.labasset.account.entity.SysLab;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * sys_lab 的持久化入口（S03）。
 */
@Mapper
public interface SysLabMapper {

    String COLUMNS = "id, lab_code, name, location, responsible_user_id, enabled, remark, created_at, updated_at";

    @Insert("INSERT INTO sys_lab (lab_code, name, location, responsible_user_id, enabled, remark) "
            + "VALUES (#{labCode}, #{name}, #{location}, #{responsibleUserId}, COALESCE(#{enabled}, 1), #{remark})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(SysLab lab);

    /** 列表分页（S15）：q 匹配编码/名称/位置，status 用 enabled 过滤。 */
    @Select("<script>SELECT " + COLUMNS + " FROM sys_lab"
            + "<where>"
            + "<if test='q != null'> AND (lab_code LIKE CONCAT('%', #{q}, '%') OR name LIKE CONCAT('%', #{q}, '%')"
            + " OR location LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='enabled != null'> AND enabled = #{enabled}</if>"
            + "<if test='labId != null'> AND id = #{labId}</if>"
            + "</where> ORDER BY created_at DESC, id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<com.labasset.account.entity.SysLab> search(@Param("q") String q, @Param("enabled") Integer enabled,
                                                   @Param("labId") Long labId,
                                                   @Param("offset") int offset, @Param("size") int size);

    @Select("<script>SELECT COUNT(*) FROM sys_lab"
            + "<where>"
            + "<if test='q != null'> AND (lab_code LIKE CONCAT('%', #{q}, '%') OR name LIKE CONCAT('%', #{q}, '%')"
            + " OR location LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='enabled != null'> AND enabled = #{enabled}</if>"
            + "<if test='labId != null'> AND id = #{labId}</if>"
            + "</where></script>")
    long countSearch(@Param("q") String q, @Param("enabled") Integer enabled, @Param("labId") Long labId);

    /**
     * 启停与新业务共享的行锁入口：发新申请/借出/入库前先锁这一行再看 enabled，
     * 停用操作锁同一行，于是两者天然串行——要么业务先拿到锁并看到启用，要么停用先提交让业务看到停用。
     */
    @Select("SELECT " + COLUMNS + " FROM sys_lab WHERE id = #{id} FOR UPDATE")
    com.labasset.account.entity.SysLab selectByIdForUpdate(Long id);

    @Update("UPDATE sys_lab SET name = #{name}, location = #{location}, remark = #{remark}, "
            + "responsible_user_id = #{responsibleUserId}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateFields(@Param("id") Long id, @Param("name") String name, @Param("location") String location,
                     @Param("remark") String remark, @Param("responsibleUserId") Long responsibleUserId);

    @Update("UPDATE sys_lab SET enabled = #{enabled}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateEnabled(@Param("id") Long id, @Param("enabled") int enabled);

    @Delete("DELETE FROM sys_lab WHERE id = #{id}")
    int deleteById(Long id);

    @Select("SELECT " + COLUMNS + " FROM sys_lab WHERE id = #{id}")
    SysLab selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM sys_lab WHERE lab_code = #{labCode}")
    SysLab selectByCode(String labCode);

    @Select("SELECT COUNT(*) FROM sys_lab WHERE lab_code = #{labCode}")
    int countByCode(String labCode);
}