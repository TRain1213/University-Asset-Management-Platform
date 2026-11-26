package com.labasset.document.mapper;

import com.labasset.document.entity.StockIssueOrder;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * `stock_issue_order` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface StockIssueOrderMapper {

    String COLUMNS = "id, order_no, consumable_apply_id, lab_id, lab_name_snapshot, recipient_id, recipient_name_snapshot, issued_by, issued_at, remark, created_at";

    @Insert("INSERT INTO stock_issue_order (order_no, consumable_apply_id, lab_id, lab_name_snapshot, recipient_id, recipient_name_snapshot, issued_by, issued_at, remark) "
            + "VALUES (#{orderNo}, #{consumableApplyId}, #{labId}, #{labNameSnapshot}, #{recipientId}, #{recipientNameSnapshot}, #{issuedBy}, #{issuedAt}, #{remark})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(StockIssueOrder row);

    @Select("SELECT " + COLUMNS + " FROM stock_issue_order WHERE id = #{id}")
    StockIssueOrder selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM stock_issue_order WHERE consumable_apply_id = #{value}")
    List<StockIssueOrder> selectByConsumableApplyId(Long value);

    /** 一申请最多一张发放单（uq_issue_apply）：发放前用计数做守卫。 */
    @Select("SELECT COUNT(*) FROM stock_issue_order WHERE consumable_apply_id = #{value}")
    long countByApplyId(Long value);

    @Select("SELECT COUNT(*) FROM stock_issue_order WHERE order_no LIKE CONCAT(#{prefix}, '%')")
    long countByPrefix(@Param("prefix") String prefix);
}
