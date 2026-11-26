package com.labasset.document.mapper;

import com.labasset.document.entity.StockRecord;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `stock_record` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface StockRecordMapper {

    String COLUMNS = "id, consumable_id, stock_in_order_item_id, stock_issue_order_item_id, direction, quantity_delta, stock_before, stock_after, operated_by, occurred_at, created_at";

    @Insert("INSERT INTO stock_record (consumable_id, stock_in_order_item_id, stock_issue_order_item_id, direction, quantity_delta, stock_before, stock_after, operated_by, occurred_at) "
            + "VALUES (#{consumableId}, #{stockInOrderItemId}, #{stockIssueOrderItemId}, #{direction}, #{quantityDelta}, #{stockBefore}, #{stockAfter}, #{operatedBy}, #{occurredAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(StockRecord row);

    @Select("SELECT " + COLUMNS + " FROM stock_record WHERE id = #{id}")
    StockRecord selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM stock_record WHERE consumable_id = #{value}")
    List<StockRecord> selectByConsumableId(Long value);
}
