package com.labasset.document.mapper;

import com.labasset.document.entity.ConsumableApply;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * `consumable_apply` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface ConsumableApplyMapper {

    String COLUMNS = "id, apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, purpose, status, submitted_at, created_at, updated_at";

    @Insert("INSERT INTO consumable_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, purpose, status, submitted_at) "
            + "VALUES (#{applyNo}, #{applicantId}, #{labId}, #{applicantNameSnapshot}, #{labNameSnapshot}, #{purpose}, #{status}, #{submittedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(ConsumableApply row);

    @Select("SELECT " + COLUMNS + " FROM consumable_apply WHERE id = #{id}")
    ConsumableApply selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM consumable_apply WHERE applicant_id = #{value}")
    List<ConsumableApply> selectByApplicantId(Long value);

    /** 审核走这里：先锁单据行，再判状态与写入。 */
    @Select("SELECT " + COLUMNS + " FROM consumable_apply WHERE id = #{id} FOR UPDATE")
    ConsumableApply selectByIdForUpdate(@Param("id") long id);

    @Update("UPDATE consumable_apply SET status = #{status}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateStatus(@Param("id") long id, @Param("status") String status);

    @Select("SELECT COUNT(*) FROM consumable_apply WHERE apply_no LIKE CONCAT(#{prefix}, '%')")
    long countByPrefix(@Param("prefix") String prefix);
}
