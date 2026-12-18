package com.labasset.stats;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 首页汇总与按品目领用统计的读模型（S40）。
 *
 * <p>口径写死在 SQL 里，避免服务层各处自己数：
 * <ul>
 *   <li>设备数按授权范围（USER 只看启用实验室的设备目录）；</li>
 *   <li>预警数按<strong>品目条数</strong>——`stock &lt; warning_threshold`，绝不折算成数量；</li>
 *   <li>待审数按「本人 / 本 lab / 全量」三种范围分别给条件；</li>
 *   <li>领用量 = `SUM(stock_issue_order_item.quantity)`，只算真实发放（`POSTED` 单据），不把申请与审核当领用。</li>
 * </ul>
 */
@Mapper
public interface StatsMapper {

    String DEVICE_SCOPE = """
            WHERE 1 = 1
            <if test="scopeLabId != null"> AND l.id = #{scopeLabId} </if>
            <if test="userVisibleOnly"> AND l.enabled = 1 </if>
            """;

    @Select("<script>SELECT COUNT(*) FROM asset_device d JOIN sys_lab l ON l.id = d.lab_id "
            + DEVICE_SCOPE + "</script>")
    long countDevices(@Param("scopeLabId") Long scopeLabId,
                      @Param("userVisibleOnly") boolean userVisibleOnly);

    String WARNING_SCOPE = """
            WHERE c.stock &lt; c.warning_threshold
            <if test="scopeLabId != null"> AND c.lab_id = #{scopeLabId} </if>
            <if test="userVisibleOnly"> AND c.enabled = 1 AND l.enabled = 1 </if>
            """;

    @Select("<script>SELECT COUNT(*) FROM consumable c JOIN sys_lab l ON l.id = c.lab_id "
            + WARNING_SCOPE + "</script>")
    long countWarningConsumables(@Param("scopeLabId") Long scopeLabId,
                                 @Param("userVisibleOnly") boolean userVisibleOnly);

    @Select("""
            <script>SELECT COUNT(*) FROM device_apply a
            WHERE a.status = 'PENDING'
            <if test="applicantId != null"> AND a.applicant_id = #{applicantId} </if>
            <if test="scopeLabId != null"> AND a.lab_id = #{scopeLabId} </if>
            </script>""")
    long countPendingDeviceApplications(@Param("applicantId") Long applicantId,
                                        @Param("scopeLabId") Long scopeLabId);

    @Select("""
            <script>SELECT COUNT(*) FROM consumable_apply a
            WHERE a.status = 'PENDING'
            <if test="applicantId != null"> AND a.applicant_id = #{applicantId} </if>
            <if test="scopeLabId != null"> AND a.lab_id = #{scopeLabId} </if>
            </script>""")
    long countPendingConsumableApplications(@Param("applicantId") Long applicantId,
                                            @Param("scopeLabId") Long scopeLabId);

    /**
     * 按品目汇总区间内的实发数量。分组带上规格与单位——不同单位不混加，这是本步最硬的一条口径。
     */
    @Select("""
            <script>SELECT c.id AS consumable_id, c.item_code, c.name, c.specification, c.unit,
                           c.lab_id, l.name AS lab_name_snapshot,
                           c.consumable_category_id AS category_id, cc.name AS category_name_snapshot,
                           c.stock AS current_stock,
                           COUNT(i.id) AS detail_row_count,
                           COALESCE(SUM(i.quantity), 0) AS issued_quantity
            FROM stock_issue_order_item i
            JOIN stock_issue_order o ON o.id = i.stock_issue_order_id
            JOIN consumable c ON c.id = i.consumable_id
            JOIN sys_lab l ON l.id = o.lab_id
            JOIN sys_consumable_category cc ON cc.id = c.consumable_category_id
            WHERE o.issued_at &gt;= #{startAt} AND o.issued_at &lt; #{endAt}
            <if test="scopeLabId != null"> AND o.lab_id = #{scopeLabId} </if>
            <if test="labId != null"> AND o.lab_id = #{labId} </if>
            <if test="consumableId != null"> AND c.id = #{consumableId} </if>
            <if test="categoryId != null"> AND c.consumable_category_id = #{categoryId} </if>
            <if test="itemCode != null"> AND c.item_code = #{itemCode} </if>
            GROUP BY c.id, c.item_code, c.name, c.specification, c.unit, c.lab_id, l.name,
                     c.consumable_category_id, cc.name, c.stock
            ORDER BY issued_quantity DESC, c.id
            </script>""")
    List<ItemStatsRow> sumIssued(@Param("startAt") LocalDateTime startAt,
                                 @Param("endAt") LocalDateTime endAt,
                                 @Param("scopeLabId") Long scopeLabId,
                                 @Param("labId") Long labId,
                                 @Param("consumableId") Long consumableId,
                                 @Param("itemCode") String itemCode,
                                 @Param("categoryId") Long categoryId);
}