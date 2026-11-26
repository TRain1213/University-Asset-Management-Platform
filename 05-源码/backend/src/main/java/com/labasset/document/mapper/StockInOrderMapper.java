package com.labasset.document.mapper;

import com.labasset.document.entity.StockInOrder;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `stock_in_order` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface StockInOrderMapper {

    String COLUMNS = "id, order_no, lab_id, lab_name_snapshot, posted_by, posted_at, source_note, remark, created_at";

    @Insert("INSERT INTO stock_in_order (order_no, lab_id, lab_name_snapshot, posted_by, posted_at, source_note, remark) "
            + "VALUES (#{orderNo}, #{labId}, #{labNameSnapshot}, #{postedBy}, #{postedAt}, #{sourceNote}, #{remark})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(StockInOrder row);

    @Select("SELECT " + COLUMNS + " FROM stock_in_order WHERE id = #{id}")
    StockInOrder selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM stock_in_order WHERE order_no = #{orderNo}")
    StockInOrder selectByOrderNo(String orderNo);
}
