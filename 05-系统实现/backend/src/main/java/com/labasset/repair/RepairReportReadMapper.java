package com.labasset.repair;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 报修单读模型（写模型是 S05 按表生成的 {@code deviceRepairReportMapper}）。
 *
 * <p>`BASE` 一段同时给列表与详情用，保证 total 与 items 自洽。
 * 处理备注与处理时刻在 DDL 里**没有列**：S30 不擅自加列，改为从同事务写下的
 * `biz_log`（action=REPAIR_PROCESSING_STARTED）里取——时间是那行的 occurred_at，
 * 备注是 detail_json.after.remark。取不到就是 null，不拿别的字段凑。
 */
@Mapper
public interface RepairReportReadMapper {

    String BASE = "FROM device_repair_report r "
            + "JOIN asset_device d ON d.id = r.asset_device_id "
            + "LEFT JOIN sys_user ru ON ru.id = r.reporter_id "
            + "LEFT JOIN device_repair_record rec ON rec.repair_report_id = r.id "
            + "LEFT JOIN sys_user hu ON hu.id = rec.handled_by ";

    String COLUMNS = "SELECT r.id, r.report_no, r.lab_id, r.lab_name_snapshot AS lab_name, "
            + "d.id AS device_id, d.asset_no, r.device_name_snapshot AS device_name, "
            + "r.reporter_id, ru.display_name AS reporter_name, r.source_return_id, "
            + "r.fault_description, r.status, r.reported_at, r.closed_at AS completed_at, "
            + "(SELECT l.occurred_at FROM biz_log l WHERE l.action = 'REPAIR_PROCESSING_STARTED' AND l.object_type = 'REPAIR_REPORT' AND l.object_id = r.id ORDER BY l.id LIMIT 1) AS processing_at, "
            + "(SELECT JSON_UNQUOTE(JSON_EXTRACT(l.detail_json, '$.after.remark')) FROM biz_log l WHERE l.action = 'REPAIR_PROCESSING_STARTED' AND l.object_type = 'REPAIR_REPORT' AND l.object_id = r.id ORDER BY l.id LIMIT 1) AS process_remark, "
            + "rec.id AS final_record_id, rec.repairer_name, rec.result, rec.process_note AS result_description, "
            + "CAST(rec.cost AS CHAR) AS cost, rec.handled_by AS record_handler_id, "
            + "hu.display_name AS record_handler_name, rec.finished_at ";

    String FILTER = "<where>"
            + "<if test='scopeReporterId != null'> AND r.reporter_id = #{scopeReporterId}</if>"
            + "<if test='scopeLabId != null'> AND r.lab_id = #{scopeLabId}</if>"
            + "<if test='labId != null'> AND r.lab_id = #{labId}</if>"
            + "<if test='deviceId != null'> AND r.asset_device_id = #{deviceId}</if>"
            + "<if test='status != null'> AND r.status = #{status}</if>"
            + "<if test='openOnly'> AND r.status &lt;&gt; 'COMPLETED'</if>"
            + "<if test='q != null'> AND (r.report_no LIKE CONCAT('%', #{q}, '%') "
            + "OR d.asset_no LIKE CONCAT('%', #{q}, '%'))</if>"
            + "</where>";

    @Select("<script>" + COLUMNS + BASE + FILTER
            + " ORDER BY r.reported_at DESC, r.id DESC LIMIT #{limit} OFFSET #{offset}" + "</script>")
    List<RepairReportRow> search(@Param("q") String q,
                                 @Param("labId") Long labId,
                                 @Param("deviceId") Long deviceId,
                                 @Param("status") String status,
                                  @Param("openOnly") boolean openOnly,
                                 @Param("scopeReporterId") Long scopeReporterId,
                                 @Param("scopeLabId") Long scopeLabId,
                                 @Param("offset") long offset,
                                 @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + BASE + FILTER + "</script>")
    long countSearch(@Param("q") String q,
                     @Param("labId") Long labId,
                     @Param("deviceId") Long deviceId,
                     @Param("status") String status,
                     @Param("openOnly") boolean openOnly,
                     @Param("scopeReporterId") Long scopeReporterId,
                     @Param("scopeLabId") Long scopeLabId);

    @Select(COLUMNS + BASE + " WHERE r.id = #{id}")
    RepairReportRow find(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM device_repair_report WHERE report_no LIKE CONCAT(#{prefix}, '%')")
    int countByPrefix(@Param("prefix") String prefix);
}