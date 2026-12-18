package com.labasset.audit;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * biz_log 的读写（S17）。命名带 Audit 前缀是为了避开 S05 里按表生成的 `document.mapper.BizLogMapper`——
 * 两个同名接口在类路径扫描时会撞 bean 名，启动直接失败。
 *
 * 查询侧刻意只取 detail_json 里的 summary 与 requestId 两个标量，不把整个 JSON 吐出来——
 * API-093 的口径是「脱敏投影，严禁任意 before/after 检索」。
 */
@Mapper
public interface AuditLogMapper {

    @Insert("INSERT INTO biz_log (actor_id, actor_name_snapshot, action, object_type, object_id, object_label_snapshot, "
            + "lab_id_snapshot, lab_name_snapshot, detail_json, occurred_at) "
            + "VALUES (#{actorId}, #{actorNameSnapshot}, #{action}, #{objectType}, #{objectId}, #{objectLabelSnapshot}, "
            + "#{labIdSnapshot}, #{labNameSnapshot}, #{detailJson}, #{occurredAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(BizLogEntry entry);

    String SELECT = "SELECT l.id AS id, l.actor_id AS actorId, l.actor_name_snapshot AS actorName, l.action AS action, "
            + "l.object_type AS resourceType, l.object_id AS resourceId, l.lab_id_snapshot AS labId, "
            + "l.occurred_at AS eventAt, "
            + "JSON_UNQUOTE(JSON_EXTRACT(l.detail_json, '$.summary')) AS summary, "
            + "JSON_UNQUOTE(JSON_EXTRACT(l.detail_json, '$.requestId')) AS requestId "
            + "FROM biz_log l";

    String WHERE = "<where>"
            + " l.occurred_at &gt;= #{from} AND l.occurred_at &lt; #{to}"
            + "<if test='q != null'> AND JSON_UNQUOTE(JSON_EXTRACT(l.detail_json, '$.summary')) LIKE CONCAT('%', #{q}, '%')</if>"
            + "<if test='labId != null'> AND l.lab_id_snapshot = #{labId}</if>"
            + "<if test='resourceType != null'> AND l.object_type = #{resourceType}</if>"
            + "<if test='resourceId != null'> AND l.object_id = #{resourceId}</if>"
            + "<if test='excludeUser'> AND l.object_type &lt;&gt; 'USER'</if>"
            + "<if test='scopeLabId != null'> AND l.object_type &lt;&gt; 'USER'"
            + " AND (l.lab_id_snapshot = #{scopeLabId} OR (l.lab_id_snapshot IS NULL"
            + " AND l.object_type IN ('DEVICE_CATEGORY', 'CONSUMABLE_CATEGORY', 'DEVICE_MODEL')))</if>"
            + "</where>";

    @Select("<script>" + SELECT + WHERE + " ORDER BY l.occurred_at DESC, l.id DESC"
            + " LIMIT #{limit} OFFSET #{offset}</script>")
    List<BizLogRow> search(@Param("from") LocalDateTime from,
                           @Param("to") LocalDateTime to,
                           @Param("q") String q,
                           @Param("labId") Long labId,
                           @Param("resourceType") String resourceType,
                           @Param("resourceId") Long resourceId,
                           @Param("scopeLabId") Long scopeLabId,
                           @Param("excludeUser") boolean excludeUser,
                           @Param("offset") int offset,
                           @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) FROM biz_log l" + WHERE + "</script>")
    long countSearch(@Param("from") LocalDateTime from,
                     @Param("to") LocalDateTime to,
                     @Param("q") String q,
                     @Param("labId") Long labId,
                     @Param("resourceType") String resourceType,
                     @Param("resourceId") Long resourceId,
                     @Param("scopeLabId") Long scopeLabId,
                     @Param("excludeUser") boolean excludeUser);
}
