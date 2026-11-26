package com.labasset.document.mapper;

import com.labasset.document.entity.ConsumableApplyItem;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * `consumable_apply_item` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface ConsumableApplyItemMapper {

    String COLUMNS = "id, consumable_apply_id, consumable_id, applied_quantity, approved_quantity, consumable_name_snapshot, specification_snapshot, unit_snapshot, category_name_snapshot, remark, created_at";

    @Insert("INSERT INTO consumable_apply_item (consumable_apply_id, consumable_id, applied_quantity, approved_quantity, consumable_name_snapshot, specification_snapshot, unit_snapshot, category_name_snapshot, remark) "
            + "VALUES (#{consumableApplyId}, #{consumableId}, #{appliedQuantity}, #{approvedQuantity}, #{consumableNameSnapshot}, #{specificationSnapshot}, #{unitSnapshot}, #{categoryNameSnapshot}, #{remark})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(ConsumableApplyItem row);

    @Select("SELECT " + COLUMNS + " FROM consumable_apply_item WHERE id = #{id}")
    ConsumableApplyItem selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM consumable_apply_item WHERE consumable_apply_id = #{value}")
    List<ConsumableApplyItem> selectByHeader(Long value);

    /** 审核通过即全额：写入批准量（ck_cai_approved 要求等于申请量）。 */
    @Update("UPDATE consumable_apply_item SET approved_quantity = #{quantity} WHERE id = #{id}")
    int updateApprovedQuantity(@Param("id") long id, @Param("quantity") long quantity);
}
