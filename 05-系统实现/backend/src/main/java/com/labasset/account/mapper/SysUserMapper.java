package com.labasset.account.mapper;

import com.labasset.account.entity.SysUser;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * sys_user 的持久化入口（S03）。
 *
 * 只做本步骤需要的读写：新增、按主键/登录名查、授权版本递增。唯一性与角色合法性由数据库约束兜底，
 * 这里不做「先查再插」的重复校验（并发下也不可靠）。
 */
@Mapper
public interface SysUserMapper {

    String COLUMNS = "id, username, password_hash, display_name, role, lab_id, enabled, auth_version, contact, created_at, updated_at";

    @Insert("INSERT INTO sys_user (username, password_hash, display_name, role, lab_id, enabled, auth_version, contact) "
            + "VALUES (#{username}, #{passwordHash}, #{displayName}, #{role}, #{labId}, "
            + "COALESCE(#{enabled}, 1), COALESCE(#{authVersion}, 1), #{contact})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(SysUser user);

    @Select("SELECT " + COLUMNS + " FROM sys_user WHERE id = #{id}")
    SysUser selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM sys_user WHERE username = #{username}")
    SysUser selectByUsername(String username);

    /** 登录用：锁住该账号行，后续重验凭据与认证版本在同一事务内完成。 */
    @Select("SELECT " + COLUMNS + " FROM sys_user WHERE username = #{username} FOR UPDATE")
    SysUser selectByUsernameForUpdate(String username);

    /** 改口令、停用、重置权限时锁住目标账号行，避免与登录的并发检查错位。 */
    @Select("SELECT " + COLUMNS + " FROM sys_user WHERE id = #{id} FOR UPDATE")
    SysUser selectByIdForUpdate(Long id);

    @Select("SELECT COUNT(*) FROM sys_user WHERE username = #{username}")
    int countByUsername(String username);

    @Update("UPDATE sys_user SET auth_version = auth_version + 1, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int bumpAuthVersion(Long id);

    /** 只换口令哈希；auth_version 由调用方紧接着 bump，两步同事务。 */
    @Update("UPDATE sys_user SET password_hash = #{passwordHash}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updatePassword(@Param("id") Long id, @Param("passwordHash") String passwordHash);

    /**
     * 人员分页查询（S14）：筛选条件全部可选，固定 createdAt DESC, id DESC。
     * 授权范围由调用方先用 AccessScope 收窄成 labId 参数，mapper 不做权限判断。
     */
    @Select("<script>SELECT " + COLUMNS + " FROM sys_user"
            + "<where>"
            + "<if test='q != null'> AND (username LIKE CONCAT('%', #{q}, '%') OR display_name LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='role != null'> AND role = #{role}</if>"
            + "<if test='status != null'> AND enabled = #{status}</if>"
            + "<if test='labId != null'> AND lab_id = #{labId}</if>"
            + "</where> ORDER BY created_at DESC, id DESC LIMIT #{size} OFFSET #{offset}</script>")
    List<SysUser> search(@Param("q") String q, @Param("role") String role, @Param("status") Integer status,
                         @Param("labId") Long labId, @Param("offset") int offset, @Param("size") int size);

    @Select("<script>SELECT COUNT(*) FROM sys_user"
            + "<where>"
            + "<if test='q != null'> AND (username LIKE CONCAT('%', #{q}, '%') OR display_name LIKE CONCAT('%', #{q}, '%'))</if>"
            + "<if test='role != null'> AND role = #{role}</if>"
            + "<if test='status != null'> AND enabled = #{status}</if>"
            + "<if test='labId != null'> AND lab_id = #{labId}</if>"
            + "</where></script>")
    long countSearch(@Param("q") String q, @Param("role") String role, @Param("status") Integer status,
                     @Param("labId") Long labId);

    /** 角色与实验室原子分配；labId 传 null 即清空（SYSTEM_ADMIN 必须为空）。 */
    @Update("UPDATE sys_user SET role = #{role}, lab_id = #{labId}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateAssignment(@Param("id") Long id, @Param("role") String role, @Param("labId") Long labId);

    @Update("UPDATE sys_user SET enabled = #{enabled}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateEnabled(@Param("id") Long id, @Param("enabled") int enabled);

    /** 启用中的某角色人数，用于「最后一名系统管理员」保护。 */
    @Select("SELECT COUNT(*) FROM sys_user WHERE role = #{role} AND enabled = 1")
    long countEnabledByRole(@Param("role") String role);

    /** 行锁查询启用中的某角色全部 ID（按 ID 升序防死锁），用于并发下「最后一名系统管理员」保护。 */
    @Select("SELECT id FROM sys_user WHERE role = #{role} AND enabled = 1 ORDER BY id FOR UPDATE")
    List<Long> lockEnabledIdsByRole(@Param("role") String role);

    /** 删除无业务引用的人员；有引用时数据库外键会拒绝，由调用方转成 REFERENCE_EXISTS。 */
    @Delete("DELETE FROM sys_user WHERE id = #{id}")
    int deleteById(Long id);

    /** 只改本人可改字段；角色、lab_id、enabled、auth_version 一律不在此处。 */
    @Update("UPDATE sys_user SET display_name = #{displayName}, contact = #{contact}, updated_at = UTC_TIMESTAMP(6) "
            + "WHERE id = #{id}")
    int updateProfile(@Param("id") Long id, @Param("displayName") String displayName, @Param("contact") String contact);
}
