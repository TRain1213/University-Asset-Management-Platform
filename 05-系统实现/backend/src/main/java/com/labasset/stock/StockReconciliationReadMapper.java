package com.labasset.stock;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 库存与流水净变动核对（S38）。
 *
 * <p>每条耗材一行：当前 `stock`、历史净变动 `COALESCE(SUM(quantity_delta), 0)`、两者之差。
 * 库存与流水在同一条语句里读，因此是同一一致性快照；不跨品目、不跨单位相加。
 *
 * <p>`matched` 的筛选放在外层（对差值的表达式做比较），这样 `COUNT` 与 `SEARCH` 用同一段条件，
 * 总数与列表永远对得上。
 */
@Mapper
public interface StockReconciliationReadMapper {

    String BASE = """
            SELECT c.id AS consumable_id, c.lab_id, l.name AS lab_name, c.item_code, c.name,
                   c.specification, c.unit, c.stock,
                   COALESCE((SELECT SUM(sr.quantity_delta) FROM stock_record sr WHERE sr.consumable_id = c.id), 0)
                     AS ledger_net_change
            FROM consumable c
            JOIN sys_lab l ON l.id = c.lab_id
            """;

    String FILTER = """
            WHERE 1 = 1
            <if test="scopeLabId != null">
              AND c.lab_id = #{scopeLabId}
            </if>
            <if test="labId != null">
              AND c.lab_id = #{labId}
            </if>
            <if test="consumableId != null">
              AND c.id = #{consumableId}
            </if>
            <if test="keyword != null">
              AND (c.item_code LIKE CONCAT('%', #{keyword}, '%')
                   OR c.name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="matched != null">
              AND (c.stock - COALESCE((SELECT SUM(sr2.quantity_delta) FROM stock_record sr2 WHERE sr2.consumable_id = c.id), 0))
                  <choose>
                    <when test="matched"> = 0 </when>
                    <otherwise> != 0 </otherwise>
                  </choose>
            </if>
            """;

    String SEARCH_SQL = "<script>" + BASE + FILTER + """
            ORDER BY c.created_at DESC, c.id DESC
            LIMIT #{size} OFFSET #{offset}
            </script>""";

    String COUNT_SQL = "<script>SELECT COUNT(*) FROM consumable c JOIN sys_lab l ON l.id = c.lab_id " + FILTER + "</script>";

    @Select(SEARCH_SQL)
    List<StockReconciliationRow> search(@Param("scopeLabId") Long scopeLabId,
                                        @Param("labId") Long labId,
                                        @Param("consumableId") Long consumableId,
                                        @Param("keyword") String keyword,
                                        @Param("matched") Boolean matched,
                                        @Param("offset") long offset,
                                        @Param("size") long size);

    @Select(COUNT_SQL)
    long count(@Param("scopeLabId") Long scopeLabId,
               @Param("labId") Long labId,
               @Param("consumableId") Long consumableId,
               @Param("keyword") String keyword,
               @Param("matched") Boolean matched);
}