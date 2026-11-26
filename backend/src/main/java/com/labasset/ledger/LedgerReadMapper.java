package com.labasset.ledger;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 台账条目读模型（S37）。
 *
 * <p>台账不讲业务历史，所以这里把目标资产的「当前」状态一次捞齐：设备侧连型号与类别并现算三个业务事实
 * （有效借用、待确认归还、未闭合报修），耗材侧连品目与类别取库存与阈值。位置与状态都是只读引用，
 * 台账里没有它们自己的列。
 *
 * <p>范围过滤放在 SQL 里（先过滤再 COUNT），保证 total 与 items 是同一个集合——所以列清单与 FROM 子句
 * 分开拼，COUNT 用同一段 FROM 与 FILTER，不能拿整条 SELECT 去代替计数。
 */
@Mapper
public interface LedgerReadMapper {

    String COLUMNS = """
            e.id, e.asset_device_id, e.consumable_id, e.responsible_user_id,
            u.display_name AS keeper_name, e.remark, e.maintained_at,
            COALESCE(d.lab_id, c.lab_id) AS lab_id, l.name AS lab_name,
            d.asset_no, d.name AS device_name, d.device_model_id, m.name AS model_name,
            m.device_category_id AS device_category_id, dc.name AS device_category_name,
            d.location AS storage_location, d.remark AS device_remark,
            d.created_at AS device_created_at, d.updated_at AS device_updated_at,
            d.acquired_at, d.serial_no, d.restrict_flag,
            l.enabled AS lab_enabled, m.enabled AS model_enabled, dc.enabled AS category_enabled,
            (SELECT COUNT(*) FROM asset_borrow b
              WHERE b.asset_device_id = d.id AND b.ended_at IS NULL) AS active_borrows,
            (SELECT COUNT(*) FROM device_return r JOIN asset_borrow b2 ON b2.id = r.borrow_id
              WHERE b2.asset_device_id = d.id AND b2.ended_at IS NULL AND r.status = 'PENDING') AS pending_returns,
            (SELECT COUNT(*) FROM device_repair_report p
              WHERE p.asset_device_id = d.id AND p.status != 'COMPLETED') AS open_reports,
            c.item_code, c.name AS consumable_name, c.specification, c.unit,
            c.consumable_category_id, cc.name AS consumable_category_name,
            c.stock, c.warning_threshold, c.remark AS consumable_remark,
            c.created_at AS consumable_created_at, c.updated_at AS consumable_updated_at,
            c.enabled AS consumable_status
            """;

    String FROM = """
            FROM ledger_entry e
            LEFT JOIN asset_device d ON d.id = e.asset_device_id
            LEFT JOIN sys_device_model m ON m.id = d.device_model_id
            LEFT JOIN sys_device_category dc ON dc.id = m.device_category_id
            LEFT JOIN consumable c ON c.id = e.consumable_id
            LEFT JOIN sys_consumable_category cc ON cc.id = c.consumable_category_id
            LEFT JOIN sys_lab l ON l.id = COALESCE(d.lab_id, c.lab_id)
            LEFT JOIN sys_user u ON u.id = e.responsible_user_id
            """;

    String FILTER = """
            WHERE 1 = 1
            <if test="scopeLabId != null">
              AND (d.lab_id = #{scopeLabId} OR c.lab_id = #{scopeLabId})
            </if>
            <if test="labId != null">
              AND (d.lab_id = #{labId} OR c.lab_id = #{labId})
            </if>
            <if test="keyword != null">
              AND (d.asset_no LIKE CONCAT('%', #{keyword}, '%')
                   OR d.name LIKE CONCAT('%', #{keyword}, '%')
                   OR c.item_code LIKE CONCAT('%', #{keyword}, '%')
                   OR c.name LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="assetType != null">
              <choose>
                <when test="'DEVICE'.equals(assetType)"> AND d.id IS NOT NULL </when>
                <otherwise> AND c.id IS NOT NULL </otherwise>
              </choose>
            </if>
            <if test="categoryId != null">
              AND (dc.id = #{categoryId} OR cc.id = #{categoryId})
            </if>
            """;

    String SEARCH_SQL = "<script>SELECT " + COLUMNS + FROM + FILTER + """
            ORDER BY e.created_at DESC, e.id DESC
            LIMIT #{size} OFFSET #{offset}
            </script>""";

    String COUNT_SQL = "<script>SELECT COUNT(*) " + FROM + FILTER + "</script>";

    String FIND_SQL = "SELECT " + COLUMNS + FROM + " WHERE e.id = #{id}";

    @Select(SEARCH_SQL)
    List<LedgerEntryRow> search(@Param("scopeLabId") Long scopeLabId,
                                @Param("labId") Long labId,
                                @Param("keyword") String keyword,
                                @Param("assetType") String assetType,
                                @Param("categoryId") Long categoryId,
                                @Param("offset") long offset,
                                @Param("size") long size);

    @Select(COUNT_SQL)
    long count(@Param("scopeLabId") Long scopeLabId,
               @Param("labId") Long labId,
               @Param("keyword") String keyword,
               @Param("assetType") String assetType,
               @Param("categoryId") Long categoryId);

    @Select(FIND_SQL)
    LedgerEntryRow find(@Param("id") long id);
}