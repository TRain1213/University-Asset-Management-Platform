package com.labasset.document.mapper;

import com.labasset.document.entity.DeviceApplyItem;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `device_apply_item` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface DeviceApplyItemMapper {

    String COLUMNS = "id, device_apply_id, line_no, asset_device_id, asset_no_snapshot, device_name_snapshot, model_name_snapshot, category_name_snapshot, specification_snapshot, remark, created_at";

    @Insert("INSERT INTO device_apply_item (device_apply_id, line_no, asset_device_id, asset_no_snapshot, device_name_snapshot, model_name_snapshot, category_name_snapshot, specification_snapshot, remark) "
            + "VALUES (#{deviceApplyId}, #{lineNo}, #{assetDeviceId}, #{assetNoSnapshot}, #{deviceNameSnapshot}, #{modelNameSnapshot}, #{categoryNameSnapshot}, #{specificationSnapshot}, #{remark})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(DeviceApplyItem row);

    @Select("SELECT " + COLUMNS + " FROM device_apply_item WHERE id = #{id}")
    DeviceApplyItem selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM device_apply_item WHERE device_apply_id = #{value}")
    List<DeviceApplyItem> selectByHeader(Long value);
}
