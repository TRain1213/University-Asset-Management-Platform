package com.labasset.repair;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 维修记录读模型（API-066/067）。
 *
 * <p>范围按**报修单的申请人**判：USER 只看自己报修的记录，ASSET_ADMIN 看本实验室，SYSTEM_ADMIN 全量。
 */
@Mapper
public interface RepairRecordReadMapper {

    String BASE = "FROM device_repair_record rec "
            + "JOIN device_repair_report r ON r.id = rec.repair_report_id "
            + "JOIN asset_device d ON d.id = r.asset_device_id "
            + "LEFT JOIN sys_user hu ON hu.id = rec.handled_by ";

    String COLUMNS = "SELECT rec.id, rec.repair_report_id AS report_id, r.report_no, "
            + "d.id AS device_id, d.asset_no, r.device_name_snapshot AS device_name, "
            + "r.lab_id, r.lab_name_snapshot AS lab_name, r.fault_description, rec.repairer_name, rec.result, "
            + "rec.process_note AS result_description, CAST(rec.cost AS CHAR) AS cost, "
            + "rec.handled_by AS recorder_id, hu.display_name AS recorder_name, "
            + "r.reporter_id, rec.finished_at ";

    String FILTER = "<where>"
            + "<if test='scopeReporterId != null'> AND r.reporter_id = #{scopeReporterId}</if>"
            + "<if test='scopeLabId != null'> AND r.lab_id = #{scopeLabId}</if>"
            + "<if test='labId != null'> AND r.lab_id = #{labId}</if>"
            + "<if test='deviceId != null'> AND r.asset_device_id = #{deviceId}</if>"
            + "<if test='result != null'> AND rec.result = #{result}</if>"
            + "<if test='q != null'> AND (r.report_no LIKE CONCAT('%', #{q}, '%') "
            + "OR d.asset_no LIKE CONCAT('%', #{q}, '%'))</if>"
            + "</where>";

    @Select("<script>" + COLUMNS + BASE + FILTER
            + " ORDER BY rec.finished_at DESC, rec.id DESC LIMIT #{limit} OFFSET #{offset}" + "</script>")
    List<RepairRecordRow> search(@Param("q") String q,
                                 @Param("labId") Long labId,
                                 @Param("deviceId") Long deviceId,
                                 @Param("result") String result,
                                 @Param("scopeReporterId") Long scopeReporterId,
                                 @Param("scopeLabId") Long scopeLabId,
                                 @Param("offset") long offset,
                                 @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + BASE + FILTER + "</script>")
    long countSearch(@Param("q") String q,
                     @Param("labId") Long labId,
                     @Param("deviceId") Long deviceId,
                     @Param("result") String result,
                     @Param("scopeReporterId") Long scopeReporterId,
                     @Param("scopeLabId") Long scopeLabId);

    @Select(COLUMNS + BASE + " WHERE rec.repair_report_id = #{id}")
    RepairRecordRow findByReport(@Param("id") long reportId);

    @Select(COLUMNS + BASE + " WHERE rec.id = #{id}")
    RepairRecordRow find(@Param("id") long id);
}