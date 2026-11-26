package com.labasset.document.mapper;

import com.labasset.document.entity.StockIssueOrderItem;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `stock_issue_order_item` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface StockIssueOrderItemMapper {

    String COLUMNS = "id, stock_issue_order_id, consumable_apply_item_id, consumable_id, quantity, consumable_name_snapshot, specification_snapshot, unit_snapshot, category_name_snapshot, remark, created_at";

    @Insert("INSERT INTO stock_issue_order_item (stock_issue_order_id, consumable_apply_item_id, consumable_id, quantity, consumable_name_snapshot, specification_snapshot, unit_snapshot, category_name_snapshot, remark) "
            + "VALUES (#{stockIssueOrderId}, #{consumableApplyItemId}, #{consumableId}, #{quantity}, #{consumableNameSnapshot}, #{specificationSnapshot}, #{unitSnapshot}, #{categoryNameSnapshot}, #{remark})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(StockIssueOrderItem row);

    @Select("SELECT " + COLUMNS + " FROM stock_issue_order_item WHERE id = #{id}")
    StockIssueOrderItem selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM stock_issue_order_item WHERE stock_issue_order_id = #{value}")
    List<StockIssueOrderItem> selectByHeader(Long value);
}
