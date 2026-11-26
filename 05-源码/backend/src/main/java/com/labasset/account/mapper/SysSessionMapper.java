package com.labasset.account.mapper;

import com.labasset.account.entity.SysSession;

import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * sys_session 的持久化入口（S03）。
 *
 * token_hash / csrf_token_hash 传入前必须已是 32 字节摘要；本接口不接收明文令牌，也不做哈希。
 */
@Mapper
public interface SysSessionMapper {

    String COLUMNS = "id, user_id, auth_version, token_hash, csrf_token_hash, expires_at, revoked_at, created_at";

    @Insert("INSERT INTO sys_session (user_id, auth_version, token_hash, csrf_token_hash, expires_at) "
            + "VALUES (#{userId}, #{authVersion}, #{tokenHash}, #{csrfTokenHash}, #{expiresAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(SysSession session);

    @Select("SELECT " + COLUMNS + " FROM sys_session WHERE id = #{id}")
    SysSession selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM sys_session WHERE token_hash = #{tokenHash}")
    SysSession selectByTokenHash(byte[] tokenHash);

    @Update("UPDATE sys_session SET revoked_at = UTC_TIMESTAMP(6) WHERE id = #{id} AND revoked_at IS NULL")
    int revoke(Long id);

    /** 口令变更或账号停用时，一次性撤销该账号的全部有效会话。 */
    @Update("UPDATE sys_session SET revoked_at = UTC_TIMESTAMP(6) WHERE user_id = #{userId} AND revoked_at IS NULL")
    int revokeAllByUser(@Param("userId") Long userId);

    @Update("UPDATE sys_session SET expires_at = #{expiresAt} WHERE id = #{id} AND revoked_at IS NULL")
    int touchExpiry(@Param("id") Long id, @Param("expiresAt") LocalDateTime expiresAt);
}
