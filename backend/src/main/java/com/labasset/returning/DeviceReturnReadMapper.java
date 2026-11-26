package com.labasset.returning;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 归还记录读模型（写模型是 S05 按表生成的 `deviceReturnMapper`）。
 *
 * <p>列表与 total 复用同一段 FROM/WHERE，保证「total 与 items 自洽」；
 * `q` 只匹配设备资产编号与源申请单号（API-057 的 postconditions）。
 */
@Mapper
public interface DeviceReturnReadMapper {

    String BASE = "FROM device_return r "
            + "JOIN asset_borrow b ON b.id = r.borrow_id "
            + "JOIN device_apply_item i ON i.id = b.device_apply_item_id "
            + "JOIN device_apply da ON da.id = i.device_apply_id "
            + "JOIN asset_device d ON d.id = b.asset_device_id "
            + "LEFT JOIN sys_user ru ON ru.id = r.returned_by "
            + "LEFT JOIN sys_user cu ON cu.id = r.confirmed_by ";

    String COLUMNS = "SELECT r.id, r.borrow_id, b.asset_device_id AS device_id, da.lab_id AS lab_id, "
            + "da.id AS apply_id, da.apply_no, da.applicant_id, d.asset_no, d.name AS device_name, "
            + "r.returned_by AS registrant_id, ru.display_name AS registrant_name, "
            + "r.condition_note, r.status, r.submitted_at, "
            + "r.confirmed_by AS confirmer_id, cu.display_name AS confirmer_name, r.confirmed_at ";

    String FILTER = "<where>"
            + "<if test='scopeApplicantId != null'> AND da.applicant_id = #{scopeApplicantId}</if>"
            + "<if test='scopeLabId != null'> AND da.lab_id = #{scopeLabId}</if>"
            + "<if test='labId != null'> AND da.lab_id = #{labId}</if>"
            + "<if test='status != null'> AND r.status = #{status}</if>"
            + "<if test='q != null'> AND (d.asset_no LIKE CONCAT('%', #{q}, '%') "
            + "OR da.apply_no LIKE CONCAT('%', #{q}, '%'))</if>"
            + "</where>";

    @Select("<script>" + COLUMNS + BASE + FILTER
            + " ORDER BY r.submitted_at DESC, r.id DESC LIMIT #{limit} OFFSET #{offset}" + "</script>")
    List<DeviceReturnRow> search(@Param("q") String q,
                                 @Param("labId") Long labId,
                                 @Param("status") String status,
                                 @Param("scopeApplicantId") Long scopeApplicantId,
                                 @Param("scopeLabId") Long scopeLabId,
                                 @Param("offset") long offset,
                                 @Param("limit") int limit);

    @Select("<script>SELECT COUNT(*) " + BASE + FILTER + "</script>")
    long countSearch(@Param("q") String q,
                     @Param("labId") Long labId,
                     @Param("status") String status,
                     @Param("scopeApplicantId") Long scopeApplicantId,
                     @Param("scopeLabId") Long scopeLabId);

    @Select(COLUMNS + BASE + " WHERE r.id = #{id}")
    DeviceReturnRow find(@Param("id") long id);
}
