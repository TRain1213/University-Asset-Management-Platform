package com.labasset.document.mapper;

import com.labasset.document.entity.AssetBorrow;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `asset_borrow` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface AssetBorrowMapper {

    String COLUMNS = "id, device_apply_item_id, asset_device_id, borrower_id, borrowed_by, borrowed_at, due_at, ended_at, active_generated, created_at";

    // active_generated 是 STORED 生成列（ended_at IS NULL 时等于 asset_device_id），由库自己算，不能写。
    @Insert("INSERT INTO asset_borrow (device_apply_item_id, asset_device_id, borrower_id, borrowed_by, borrowed_at, due_at, ended_at) "
            + "VALUES (#{deviceApplyItemId}, #{assetDeviceId}, #{borrowerId}, #{borrowedBy}, #{borrowedAt}, #{dueAt}, #{endedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(AssetBorrow row);

    @Select("SELECT " + COLUMNS + " FROM asset_borrow WHERE id = #{id}")
    AssetBorrow selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM asset_borrow WHERE device_apply_item_id = #{value}")
    List<AssetBorrow> selectByApplyItem(Long value);

    @Select("SELECT " + COLUMNS + " FROM asset_borrow WHERE id = #{id} FOR UPDATE")
    AssetBorrow selectByIdForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM asset_borrow WHERE asset_device_id = #{id} AND ended_at IS NULL LIMIT 1")
    AssetBorrow selectActiveByDevice(@org.apache.ibatis.annotations.Param("id") Long id);

    @Select("SELECT COUNT(*) FROM asset_borrow WHERE device_apply_item_id = #{value}")
    int countByApplyItem(Long value);

    @org.apache.ibatis.annotations.Update("UPDATE asset_borrow SET ended_at = #{endedAt} WHERE id = #{id} AND ended_at IS NULL")
    int closeBorrow(@org.apache.ibatis.annotations.Param("id") Long id,
                    @org.apache.ibatis.annotations.Param("endedAt") java.time.LocalDateTime endedAt);
}
