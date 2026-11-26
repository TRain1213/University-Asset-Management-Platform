package com.labasset.masterdata.mapper;

import com.labasset.masterdata.entity.AssetDevice;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * asset_device（E06 单件设备）的持久化入口（S04）。
 *
 * 只做登记与查询；借用限制的置位/解除属于报修与撤回流程（后续步骤），不在本接口里改 restrict_flag。
 */
@Mapper
public interface AssetDeviceMapper {

    String COLUMNS = "id, asset_no, name, lab_id, device_model_id, serial_no, location, restrict_flag, acquired_at, remark, created_by, created_at, updated_at";

    @Insert("INSERT INTO asset_device (asset_no, name, lab_id, device_model_id, serial_no, location, restrict_flag, acquired_at, remark, created_by) "
            + "VALUES (#{assetNo}, #{name}, #{labId}, #{deviceModelId}, #{serialNo}, #{location}, COALESCE(#{restrictFlag}, 0), #{acquiredAt}, #{remark}, #{createdBy})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(AssetDevice device);

    @Select("SELECT " + COLUMNS + " FROM asset_device WHERE id = #{id}")
    AssetDevice selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM asset_device WHERE asset_no = #{assetNo}")
    AssetDevice selectByAssetNo(String assetNo);

    @Select("SELECT COUNT(*) FROM asset_device WHERE asset_no = #{assetNo}")
    int countByAssetNo(String assetNo);

    /** 型号被多少台设备引用（S16 删除提示要用数量，不能只说「已被引用」）。 */
    @Select("SELECT " + COLUMNS + " FROM asset_device WHERE id = #{id} FOR UPDATE")
    AssetDevice selectByIdForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);

    @org.apache.ibatis.annotations.Update("UPDATE asset_device SET restrict_flag = #{flag}, updated_at = UTC_TIMESTAMP(6) WHERE id = #{id}")
    int updateRestrictFlag(@org.apache.ibatis.annotations.Param("id") Long id, @org.apache.ibatis.annotations.Param("flag") int flag);

    @Select("SELECT COUNT(*) FROM asset_device WHERE device_model_id = #{deviceModelId}")
    int countByModel(Long deviceModelId);
}