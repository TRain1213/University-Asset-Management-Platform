package com.labasset.myrecord;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * P29 本人事件投影的只读入口（S41）。
 *
 * 范围一律在 SQL 里先裁剪再分页：USER 只看本人提交或本人业务链上的事件；
 * ASSET_ADMIN 只看本人办理且仍属当前实验室（或全局分类、型号这类无实验室事件）；
 * SYSTEM_ADMIN 只看本人管理事件。别人的事件一行都不出，也没有 ownerId 参数可传。
 *
 * detail_path 由源对象是否仍存在决定：对象删掉就只留快照、不给链接，避免死链。
 */
@Mapper
public interface MyRecordReadMapper {

    @Select("""
<script>
  SELECT l.id AS id,
         l.object_type AS object_type,
         l.object_id AS object_id,
         l.object_label_snapshot AS label,
         l.lab_id_snapshot AS lab_id,
         l.action AS action,
         l.actor_id AS actor_id,
         l.actor_name_snapshot AS actor_name,
         l.occurred_at AS occurred_at,
         l.detail_json AS detail_json,
         CASE l.object_type
  WHEN 'DEVICE_APPLY' THEN (CASE WHEN EXISTS (SELECT 1 FROM device_apply x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/device-applications/', l.object_id) ELSE NULL END)
  WHEN 'CONSUMABLE_APPLY' THEN (CASE WHEN EXISTS (SELECT 1 FROM consumable_apply x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/consumable-applications/', l.object_id) ELSE NULL END)
  WHEN 'BORROW' THEN (CASE WHEN EXISTS (SELECT 1 FROM asset_borrow x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/borrows/', l.object_id) ELSE NULL END)
  WHEN 'DEVICE_RETURN' THEN (CASE WHEN EXISTS (SELECT 1 FROM device_return x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/device-returns/', l.object_id) ELSE NULL END)
  WHEN 'REPAIR_REPORT' THEN (CASE WHEN EXISTS (SELECT 1 FROM device_repair_report x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/repair-reports/', l.object_id) ELSE NULL END)
  WHEN 'REPAIR_RECORD' THEN (CASE WHEN EXISTS (SELECT 1 FROM device_repair_record x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/repair-records/', l.object_id) ELSE NULL END)
  WHEN 'ISSUE_ORDER' THEN (CASE WHEN EXISTS (SELECT 1 FROM stock_issue_order x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/issue-orders/', l.object_id) ELSE NULL END)
  WHEN 'INBOUND_ORDER' THEN (CASE WHEN EXISTS (SELECT 1 FROM stock_in_order x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/inbound-orders/', l.object_id) ELSE NULL END)
  WHEN 'DEVICE' THEN (CASE WHEN EXISTS (SELECT 1 FROM asset_device x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/devices/', l.object_id) ELSE NULL END)
  WHEN 'CONSUMABLE' THEN (CASE WHEN EXISTS (SELECT 1 FROM consumable x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/consumables/', l.object_id) ELSE NULL END)
  WHEN 'LEDGER' THEN (CASE WHEN EXISTS (SELECT 1 FROM ledger_entry x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/ledger-entries/', l.object_id) ELSE NULL END)
  WHEN 'USER' THEN (CASE WHEN EXISTS (SELECT 1 FROM sys_user x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/users/', l.object_id) ELSE NULL END)
  WHEN 'LAB' THEN (CASE WHEN EXISTS (SELECT 1 FROM sys_lab x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/labs/', l.object_id) ELSE NULL END)
  WHEN 'DEVICE_CATEGORY' THEN (CASE WHEN EXISTS (SELECT 1 FROM sys_device_category x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/device-categories/', l.object_id) ELSE NULL END)
  WHEN 'CONSUMABLE_CATEGORY' THEN (CASE WHEN EXISTS (SELECT 1 FROM sys_consumable_category x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/consumable-categories/', l.object_id) ELSE NULL END)
  WHEN 'DEVICE_MODEL' THEN (CASE WHEN EXISTS (SELECT 1 FROM sys_device_model x WHERE x.id = l.object_id) THEN CONCAT('/api/v1/device-models/', l.object_id) ELSE NULL END)
  ELSE NULL
END AS detail_path
  FROM biz_log l
  WHERE l.object_id IS NOT NULL
    AND l.object_type IN ('DEVICE_APPLY', 'CONSUMABLE_APPLY', 'BORROW', 'DEVICE_RETURN', 'REPAIR_REPORT', 'REPAIR_RECORD',
      'ISSUE_ORDER', 'INBOUND_ORDER', 'DEVICE', 'CONSUMABLE', 'LEDGER', 'USER', 'LAB',
      'DEVICE_CATEGORY', 'CONSUMABLE_CATEGORY', 'DEVICE_MODEL')
    AND
    <choose>
      <when test="role == 'USER'">
        (l.actor_id = #{meId}
      OR (l.object_type = 'DEVICE_APPLY' AND EXISTS (SELECT 1 FROM device_apply x WHERE x.id = l.object_id AND x.applicant_id = #{meId}))
      OR (l.object_type = 'CONSUMABLE_APPLY' AND EXISTS (SELECT 1 FROM consumable_apply x WHERE x.id = l.object_id AND x.applicant_id = #{meId}))
      OR (l.object_type = 'BORROW' AND EXISTS (SELECT 1 FROM asset_borrow x WHERE x.id = l.object_id AND x.borrower_id = #{meId}))
      OR (l.object_type = 'DEVICE_RETURN' AND EXISTS (SELECT 1 FROM device_return x WHERE x.id = l.object_id AND x.returned_by = #{meId}))
      OR (l.object_type = 'REPAIR_REPORT' AND EXISTS (SELECT 1 FROM device_repair_report x WHERE x.id = l.object_id AND x.reporter_id = #{meId}))
      OR (l.object_type = 'ISSUE_ORDER' AND EXISTS (SELECT 1 FROM stock_issue_order x WHERE x.id = l.object_id AND x.recipient_id = #{meId}))
      OR (l.object_type = 'REPAIR_RECORD' AND EXISTS (SELECT 1 FROM device_repair_record x JOIN device_repair_report p ON p.id = x.repair_report_id WHERE x.id = l.object_id AND p.reporter_id = #{meId}))
  )
      </when>
      <when test="role == 'ASSET_ADMIN'">
        l.actor_id = #{meId}
        AND (l.lab_id_snapshot IS NULL OR l.lab_id_snapshot = #{scopeLabId})
      </when>
      <otherwise>
        l.actor_id = #{meId}
      </otherwise>
    </choose>
    <if test="recordType != null"> AND l.object_type = #{recordType} </if>
    <if test="action != null"> AND l.action = #{action} </if>
    <if test="keyword != null"> AND (l.object_label_snapshot LIKE CONCAT('%', #{keyword}, '%') OR CAST(l.object_id AS CHAR) = #{keyword}) </if>
    <if test="from != null"> AND l.occurred_at &gt;= #{from} </if>
    <if test="to != null"> AND l.occurred_at &lt; #{to} </if>
  ORDER BY l.occurred_at DESC, l.id DESC
  LIMIT #{offset}, #{size}
</script>
""")
    List<MyRecordRow> search(@Param("role") String role,
                             @Param("meId") long meId,
                             @Param("scopeLabId") Long scopeLabId,
                             @Param("recordType") String recordType,
                             @Param("action") String action,
                             @Param("keyword") String keyword,
                             @Param("from") LocalDateTime from,
                             @Param("to") LocalDateTime to,
                             @Param("offset") int offset,
                             @Param("size") int size);

    @Select("""
<script>
  SELECT COUNT(*)
  FROM biz_log l
  WHERE l.object_id IS NOT NULL
    AND l.object_type IN ('DEVICE_APPLY', 'CONSUMABLE_APPLY', 'BORROW', 'DEVICE_RETURN', 'REPAIR_REPORT', 'REPAIR_RECORD',
      'ISSUE_ORDER', 'INBOUND_ORDER', 'DEVICE', 'CONSUMABLE', 'LEDGER', 'USER', 'LAB',
      'DEVICE_CATEGORY', 'CONSUMABLE_CATEGORY', 'DEVICE_MODEL')
    AND
    <choose>
      <when test="role == 'USER'">
        (l.actor_id = #{meId}
      OR (l.object_type = 'DEVICE_APPLY' AND EXISTS (SELECT 1 FROM device_apply x WHERE x.id = l.object_id AND x.applicant_id = #{meId}))
      OR (l.object_type = 'CONSUMABLE_APPLY' AND EXISTS (SELECT 1 FROM consumable_apply x WHERE x.id = l.object_id AND x.applicant_id = #{meId}))
      OR (l.object_type = 'BORROW' AND EXISTS (SELECT 1 FROM asset_borrow x WHERE x.id = l.object_id AND x.borrower_id = #{meId}))
      OR (l.object_type = 'DEVICE_RETURN' AND EXISTS (SELECT 1 FROM device_return x WHERE x.id = l.object_id AND x.returned_by = #{meId}))
      OR (l.object_type = 'REPAIR_REPORT' AND EXISTS (SELECT 1 FROM device_repair_report x WHERE x.id = l.object_id AND x.reporter_id = #{meId}))
      OR (l.object_type = 'ISSUE_ORDER' AND EXISTS (SELECT 1 FROM stock_issue_order x WHERE x.id = l.object_id AND x.recipient_id = #{meId}))
      OR (l.object_type = 'REPAIR_RECORD' AND EXISTS (SELECT 1 FROM device_repair_record x JOIN device_repair_report p ON p.id = x.repair_report_id WHERE x.id = l.object_id AND p.reporter_id = #{meId}))
  )
      </when>
      <when test="role == 'ASSET_ADMIN'">
        l.actor_id = #{meId}
        AND (l.lab_id_snapshot IS NULL OR l.lab_id_snapshot = #{scopeLabId})
      </when>
      <otherwise>
        l.actor_id = #{meId}
      </otherwise>
    </choose>
    <if test="recordType != null"> AND l.object_type = #{recordType} </if>
    <if test="action != null"> AND l.action = #{action} </if>
    <if test="keyword != null"> AND (l.object_label_snapshot LIKE CONCAT('%', #{keyword}, '%') OR CAST(l.object_id AS CHAR) = #{keyword}) </if>
    <if test="from != null"> AND l.occurred_at &gt;= #{from} </if>
    <if test="to != null"> AND l.occurred_at &lt; #{to} </if>
</script>
""")
    long count(@Param("role") String role,
               @Param("meId") long meId,
               @Param("scopeLabId") Long scopeLabId,
               @Param("recordType") String recordType,
               @Param("action") String action,
               @Param("keyword") String keyword,
               @Param("from") LocalDateTime from,
               @Param("to") LocalDateTime to);
}
