package com.labasset.apply;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 设备申请的读模型（S21）。
 *
 * <p>命名带 Read 是为了避开 S05 生成的 `document.mapper.DeviceApplyMapper`（同一个 bean 名会撞）。
 * 写操作仍走 S05 那两个骨架 Mapper 的 `insert`，这里只管查询与派生投影。
 *
 * <p>`progress` 与 `executionStatus` 在 SQL 里派生：列表要按它们筛选，没法先取回再在 Java 里过滤。
 * 与之对应的 Java 侧只有明细的逐件 `status`（明细不参与筛选）。
 */
@Mapper
public interface DeviceApplyReadMapper {

    String BASE = """
            SELECT a.id, a.apply_no, a.applicant_id, u.display_name AS applicant_name, a.lab_id,
                   a.lab_name_snapshot, a.purpose, a.expected_return_at, a.submitted_at, a.status,
                   (SELECT COUNT(*) FROM device_apply_item i WHERE i.device_apply_id = a.id) AS item_count,
                   (SELECT COUNT(*) FROM asset_borrow b
                      JOIN device_apply_item i ON i.id = b.device_apply_item_id
                     WHERE i.device_apply_id = a.id) AS borrow_count,
                   (SELECT COUNT(*) FROM device_return r
                      JOIN asset_borrow b ON b.id = r.borrow_id
                      JOIN device_apply_item i ON i.id = b.device_apply_item_id
                     WHERE i.device_apply_id = a.id AND r.status = 'CONFIRMED') AS returned_count,
                   (SELECT MAX(b.borrowed_at) FROM asset_borrow b
                      JOIN device_apply_item i ON i.id = b.device_apply_item_id
                     WHERE i.device_apply_id = a.id) AS lent_at,
                   ar.id AS audit_id, ar.decision AS audit_decision, ar.reason AS audit_opinion,
                   ar.reviewer_id AS reviewer_id, ru.display_name AS reviewer_name, ar.reviewed_at AS reviewed_at
              FROM device_apply a
              JOIN sys_user u ON u.id = a.applicant_id
              LEFT JOIN audit_record ar ON ar.device_apply_id = a.id
              LEFT JOIN sys_user ru ON ru.id = ar.reviewer_id
            """;

    String DERIVED = """
            SELECT v.*,
                   CASE WHEN v.status = 'PENDING' THEN 'WAIT_REVIEW'
                        WHEN v.status = 'REJECTED' THEN 'REJECTED'
                        WHEN v.borrow_count = 0 THEN 'WAIT_LEND'
                        WHEN v.returned_count = 0 THEN 'BORROWED'
                        WHEN v.returned_count = v.item_count THEN 'RETURNED'
                        ELSE 'PARTIALLY_RETURNED' END AS progress,
                   CASE WHEN v.borrow_count > 0 THEN 'LENT' ELSE 'NOT_LENT' END AS execution_status
              FROM (""" + BASE + """
            ) v
            """;

    String FILTER = """
            <where>
              <if test="scopeApplicantId != null">AND v.applicant_id = #{scopeApplicantId}</if>
              <if test="scopeLabId != null">AND v.lab_id = #{scopeLabId}</if>
              <if test="keyword != null">AND v.apply_no LIKE CONCAT('%', #{keyword}, '%')</if>
              <if test="labId != null">AND v.lab_id = #{labId}</if>
              <if test="reviewStatus != null">AND v.status = #{reviewStatus}</if>
              <if test="executionStatus != null">AND v.execution_status = #{executionStatus}</if>
              <if test="progress != null">AND v.progress = #{progress}</if>
            </where>
            """;

    String SEARCH_SQL = "<script>SELECT v.* FROM (" + DERIVED + ") v" + FILTER
            + " ORDER BY v.submitted_at DESC, v.id DESC LIMIT #{offset}, #{limit}</script>";

    String COUNT_SQL = "<script>SELECT COUNT(*) FROM (" + DERIVED + ") v" + FILTER + "</script>";

    String FIND_SQL = "<script>SELECT v.* FROM (" + DERIVED + ") v WHERE v.id = #{id}</script>";

    @Select(SEARCH_SQL)
    List<DeviceApplyRow> search(@Param("scopeApplicantId") Long scopeApplicantId,
                                @Param("scopeLabId") Long scopeLabId,
                                @Param("keyword") String keyword,
                                @Param("labId") Long labId,
                                @Param("reviewStatus") String reviewStatus,
                                @Param("executionStatus") String executionStatus,
                                @Param("progress") String progress,
                                @Param("offset") int offset,
                                @Param("limit") int limit);

    @Select(COUNT_SQL)
    long count(@Param("scopeApplicantId") Long scopeApplicantId,
               @Param("scopeLabId") Long scopeLabId,
               @Param("keyword") String keyword,
               @Param("labId") Long labId,
               @Param("reviewStatus") String reviewStatus,
               @Param("executionStatus") String executionStatus,
               @Param("progress") String progress);

    @Select(FIND_SQL)
    DeviceApplyRow find(@Param("id") long id);

    /**
     * 一批申请的明细。每次借用都取「最新一条」：一台设备可能被退过又借过，
     * 用 max(id) 拿当前那条，`ended_at` 为空就是仍在外借。
     */
    @Select("""
            <script>
            SELECT i.id, i.device_apply_id, i.line_no, i.asset_device_id, i.asset_no_snapshot,
                   i.device_name_snapshot, i.model_name_snapshot, i.category_name_snapshot, i.specification_snapshot,
                   d.lab_id AS device_lab_id, a.lab_name_snapshot AS device_lab_name,
                   m.device_category_id AS category_id, c.name AS category_name,
                   b.id AS borrow_id, b.borrowed_at, b.ended_at AS borrow_ended_at,
                   pr.id AS pending_return_id, lr.id AS last_return_id, lr.status AS last_return_status
              FROM device_apply_item i
              JOIN device_apply a ON a.id = i.device_apply_id
              JOIN asset_device d ON d.id = i.asset_device_id
              JOIN sys_device_model m ON m.id = d.device_model_id
              JOIN sys_device_category c ON c.id = m.device_category_id
              LEFT JOIN asset_borrow b ON b.id = (SELECT MAX(b2.id) FROM asset_borrow b2 WHERE b2.device_apply_item_id = i.id)
              LEFT JOIN device_return pr ON pr.borrow_id = b.id AND pr.status = 'PENDING'
              LEFT JOIN device_return lr ON lr.id = (SELECT MAX(r2.id) FROM device_return r2 WHERE r2.borrow_id = b.id)
             WHERE i.device_apply_id IN
             <foreach collection="applyIds" item="applyId" open="(" separator="," close=")">#{applyId}</foreach>
             ORDER BY i.device_apply_id, i.line_no
            </script>
            """)
    List<DeviceApplyItemRow> findItems(@Param("applyIds") List<Long> applyIds);

    /** 提交时锁内取快照：设备名称、实验室、型号、类别一次取齐。 */
    @Select("""
            SELECT d.id, d.asset_no, d.name AS device_name, d.lab_id, l.name AS lab_name,
                   m.id AS model_id, m.name AS model_name, m.specification,
                   m.device_category_id AS category_id, c.name AS category_name
              FROM asset_device d
              JOIN sys_lab l ON l.id = d.lab_id
              JOIN sys_device_model m ON m.id = d.device_model_id
              JOIN sys_device_category c ON c.id = m.device_category_id
             WHERE d.id = #{id}
            """)
    DeviceSnapshotRow selectSnapshot(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM device_apply WHERE apply_no = #{applyNo}")
    int countByApplyNo(@Param("applyNo") String applyNo);

    @Select("SELECT COUNT(*) FROM device_apply WHERE apply_no LIKE CONCAT(#{prefix}, '%')")
    int countByPrefix(@Param("prefix") String prefix);
}
