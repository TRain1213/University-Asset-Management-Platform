package com.labasset.document.mapper;

import com.labasset.document.entity.BizLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `biz_log` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface BizLogMapper {

    String COLUMNS = "id, actor_id, actor_name_snapshot, action, object_type, object_id, object_label_snapshot, lab_id_snapshot, lab_name_snapshot, detail_json, occurred_at, created_at";

    @Insert("INSERT INTO biz_log (actor_id, actor_name_snapshot, action, object_type, object_id, object_label_snapshot, lab_id_snapshot, lab_name_snapshot, detail_json, occurred_at) "
            + "VALUES (#{actorId}, #{actorNameSnapshot}, #{action}, #{objectType}, #{objectId}, #{objectLabelSnapshot}, #{labIdSnapshot}, #{labNameSnapshot}, #{detailJson}, #{occurredAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(BizLog row);

    @Select("SELECT " + COLUMNS + " FROM biz_log WHERE id = #{id}")
    BizLog selectById(Long id);
}
