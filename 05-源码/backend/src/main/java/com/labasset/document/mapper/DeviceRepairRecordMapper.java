package com.labasset.document.mapper;

import com.labasset.document.entity.DeviceRepairRecord;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `device_repair_record` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface DeviceRepairRecordMapper {

    String COLUMNS = "id, repair_report_id, repairer_name, handled_by, result, process_note, cost, finished_at, created_at";

    @Insert("INSERT INTO device_repair_record (repair_report_id, repairer_name, handled_by, result, process_note, cost, finished_at) "
            + "VALUES (#{repairReportId}, #{repairerName}, #{handledBy}, #{result}, #{processNote}, #{cost}, #{finishedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(DeviceRepairRecord row);

    @Select("SELECT " + COLUMNS + " FROM device_repair_record WHERE id = #{id}")
    DeviceRepairRecord selectById(Long id);
}
