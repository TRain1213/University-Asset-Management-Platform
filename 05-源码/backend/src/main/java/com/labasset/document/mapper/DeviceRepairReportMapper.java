package com.labasset.document.mapper;

import com.labasset.document.entity.DeviceRepairReport;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `device_repair_report` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface DeviceRepairReportMapper {

    String COLUMNS = "id, report_no, asset_device_id, lab_id, reporter_id, source_return_id, device_name_snapshot, lab_name_snapshot, fault_description, reported_at, status, closed_at, open_device_generated, created_at, updated_at";

    // open_device_generated 是 STORED 生成列（status 为 REPORTED/PROCESSING 时 = asset_device_id），
    // 绝不能出现在 INSERT 列表里，交给数据库算。
    @Insert("INSERT INTO device_repair_report (report_no, asset_device_id, lab_id, reporter_id, source_return_id, device_name_snapshot, lab_name_snapshot, fault_description, reported_at, status, closed_at) "
            + "VALUES (#{reportNo}, #{assetDeviceId}, #{labId}, #{reporterId}, #{sourceReturnId}, #{deviceNameSnapshot}, #{labNameSnapshot}, #{faultDescription}, #{reportedAt}, #{status}, #{closedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(DeviceRepairReport row);

    @Select("SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = #{id} AND status IN ('REPORTED', 'PROCESSING')")
    int countOpenByDevice(@org.apache.ibatis.annotations.Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM device_repair_report WHERE id = #{id} FOR UPDATE")
    DeviceRepairReport selectByIdForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);

    @org.apache.ibatis.annotations.Update("UPDATE device_repair_report SET status = #{status}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id} AND status = #{expected}")
    int updateStatus(@org.apache.ibatis.annotations.Param("id") Long id,
                      @org.apache.ibatis.annotations.Param("expected") String expected,
                      @org.apache.ibatis.annotations.Param("status") String status);

    @org.apache.ibatis.annotations.Update("UPDATE device_repair_report SET status = 'COMPLETED', closed_at = #{closedAt}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id} AND status = 'PROCESSING'")
    int complete(@org.apache.ibatis.annotations.Param("id") Long id,
                   @org.apache.ibatis.annotations.Param("closedAt") java.time.LocalDateTime closedAt);

    @Select("SELECT " + COLUMNS + " FROM device_repair_report WHERE id = #{id}")
    DeviceRepairReport selectById(Long id);
}
