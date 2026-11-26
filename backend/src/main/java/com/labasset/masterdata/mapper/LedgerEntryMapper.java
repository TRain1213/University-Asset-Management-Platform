package com.labasset.masterdata.mapper;

import com.labasset.masterdata.entity.LedgerEntry;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * ledger_entry（E22 资产台账条目）的持久化入口（S04）。
 *
 * 一条台账必须恰好指向一种资产（设备或耗材），由 ck_ledger_target_xor 保证；
 * 同一设备/耗材只允许一条台账，由 uq_ledger_device / uq_ledger_consumable 保证。
 */
@Mapper
public interface LedgerEntryMapper {

    String COLUMNS = "id, asset_device_id, consumable_id, responsible_user_id, remark, maintained_by, maintained_at, created_at, updated_at";

    @Insert("INSERT INTO ledger_entry (asset_device_id, consumable_id, responsible_user_id, remark, maintained_by, maintained_at) "
            + "VALUES (#{assetDeviceId}, #{consumableId}, #{responsibleUserId}, #{remark}, #{maintainedBy}, #{maintainedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(LedgerEntry entry);

    @Select("SELECT " + COLUMNS + " FROM ledger_entry WHERE id = #{id}")
    LedgerEntry selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM ledger_entry WHERE asset_device_id = #{assetDeviceId}")
    LedgerEntry selectByAssetDeviceId(Long assetDeviceId);

    @Select("SELECT " + COLUMNS + " FROM ledger_entry WHERE consumable_id = #{consumableId}")
    LedgerEntry selectByConsumableId(Long consumableId);

    /** S37：维护台账前锁住这一行，与实验室行锁配合，避免两个人同时改同一条的责任人。 */
    @Select("SELECT " + COLUMNS + " FROM ledger_entry WHERE id = #{id} FOR UPDATE")
    LedgerEntry selectByIdForUpdate(Long id);

    /**
     * S37：只替换责任人与台账备注——位置、库存、在用状态一律不写（那是主数据与业务事实的地盘）。
     * 责任人为 null 表示清空；`maintained_by`/`maintained_at` 记谁在什么时候维护过。
     */
    @Update("UPDATE ledger_entry SET responsible_user_id = #{responsibleUserId}, remark = #{remark}, "
            + "maintained_by = #{maintainedBy}, maintained_at = #{maintainedAt} WHERE id = #{id}")
    int updateKeeperAndRemark(@Param("id") long id,
                              @Param("responsibleUserId") Long responsibleUserId,
                              @Param("remark") String remark,
                              @Param("maintainedBy") long maintainedBy,
                              @Param("maintainedAt") java.time.LocalDateTime maintainedAt);

    /**
     * 删设备时连带删它那条自动台账（S18）。台账不是业务证据，业务历史由 device_apply_item / asset_borrow /
     * device_repair_report 拦在删除之前，所以这里不会把证据删掉。
     */
    @Delete("DELETE FROM ledger_entry WHERE asset_device_id = #{assetDeviceId}")
    int deleteByAssetDeviceId(Long assetDeviceId);

    /** S32：删无历史耗材时连带删它那条自动台账（与设备同理，台账不是业务证据）。 */
    @Delete("DELETE FROM ledger_entry WHERE consumable_id = #{consumableId}")
    int deleteByConsumableId(Long consumableId);
}