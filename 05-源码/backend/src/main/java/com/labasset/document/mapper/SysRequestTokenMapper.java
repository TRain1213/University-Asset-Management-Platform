package com.labasset.document.mapper;

import com.labasset.document.entity.SysRequestToken;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `sys_request_token` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface SysRequestTokenMapper {

    String COLUMNS = "id, user_id, action_route, idempotency_key, request_hash, state, http_status, response_json, resource_type, resource_id, completed_at, expires_at, created_at";

    @Insert("INSERT INTO sys_request_token (user_id, action_route, idempotency_key, request_hash, state, http_status, response_json, resource_type, resource_id, completed_at, expires_at) "
            + "VALUES (#{userId}, #{actionRoute}, #{idempotencyKey}, #{requestHash}, #{state}, #{httpStatus}, #{responseJson}, #{resourceType}, #{resourceId}, #{completedAt}, #{expiresAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(SysRequestToken row);

    @Select("SELECT " + COLUMNS + " FROM sys_request_token WHERE id = #{id}")
    SysRequestToken selectById(Long id);
}
