package com.labasset.document.mapper;

import com.labasset.document.entity.DeviceApply;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * `device_apply` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface DeviceApplyMapper {

    String COLUMNS = "id, apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, purpose, status, submitted_at, expected_return_at, created_at, updated_at";

    @Insert("INSERT INTO device_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, purpose, status, submitted_at, expected_return_at) "
            + "VALUES (#{applyNo}, #{applicantId}, #{labId}, #{applicantNameSnapshot}, #{labNameSnapshot}, #{purpose}, #{status}, #{submittedAt}, #{expectedReturnAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(DeviceApply row);

    @Select("SELECT " + COLUMNS + " FROM device_apply WHERE id = #{id}")
    DeviceApply selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM device_apply WHERE applicant_id = #{value}")
    List<DeviceApply> selectByApplicantId(Long value);

    /** 审核与借出都要先锁源单再重验状态（S22/S23）。 */
    @Select("SELECT " + COLUMNS + " FROM device_apply WHERE id = #{id} FOR UPDATE")
    DeviceApply selectByIdForUpdate(@Param("id") Long id);

    @Update("UPDATE device_apply SET status = #{status}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateStatus(@Param("id") Long id, @Param("status") String status);
}
