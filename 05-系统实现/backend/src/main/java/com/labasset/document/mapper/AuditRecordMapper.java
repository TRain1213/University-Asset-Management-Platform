package com.labasset.document.mapper;

import com.labasset.document.entity.AuditRecord;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `audit_record` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface AuditRecordMapper {

    String COLUMNS = "id, device_apply_id, consumable_apply_id, reviewer_id, decision, reason, reviewed_at, created_at";

    @Insert("INSERT INTO audit_record (device_apply_id, consumable_apply_id, reviewer_id, decision, reason, reviewed_at) "
            + "VALUES (#{deviceApplyId}, #{consumableApplyId}, #{reviewerId}, #{decision}, #{reason}, #{reviewedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(AuditRecord row);

    @Select("SELECT " + COLUMNS + " FROM audit_record WHERE id = #{id}")
    AuditRecord selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM audit_record WHERE device_apply_id = #{value}")
    List<AuditRecord> selectByDeviceApplyId(Long value);

    @Select("SELECT " + COLUMNS + " FROM audit_record WHERE consumable_apply_id = #{value}")
    List<AuditRecord> selectByConsumableApplyId(Long value);
}
