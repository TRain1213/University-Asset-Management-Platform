package com.labasset.borrow;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 借用的读模型（S28）。P14 要按申请号/资产号模糊找、按状态筛，所以 state 也在 SQL 里派生。
 *
 * <p>设备当前四状态所需的原始量一次带回来（与 {@code DeviceMapper.FACTS_SQL} 同一套口径），
 * 判定交给 {@link com.labasset.device.DeviceAvailability}，不在这里写第二份规则。
 */
@Mapper
public interface BorrowReadMapper {

    String BASE = """
            SELECT b.id, b.device_apply_item_id AS apply_item_id, b.asset_device_id AS device_id,
                   b.borrower_id, bu.display_name AS borrower_name,
                   b.borrowed_by AS lender_id, lu.display_name AS lender_name,
                   b.borrowed_at, b.ended_at,
                   a.id AS apply_id, a.apply_no, a.lab_id, a.lab_name_snapshot AS lab_name,
                   a.expected_return_at,
                   i.asset_no_snapshot AS asset_no, i.device_name_snapshot AS device_name,
                   i.model_name_snapshot AS model_name, i.category_name_snapshot AS category_name,
                   i.specification_snapshot AS specification,
                   m.device_category_id AS category_id,
                   r.id AS return_id, r.status AS return_status,
                   (SELECT COUNT(*) FROM asset_borrow b2
                     WHERE b2.asset_device_id = b.asset_device_id AND b2.ended_at IS NULL) AS active_borrows,
                   (SELECT COUNT(*) FROM device_return r2
                      JOIN asset_borrow b3 ON b3.id = r2.borrow_id
                     WHERE b3.asset_device_id = b.asset_device_id AND b3.ended_at IS NULL
                       AND r2.status = 'PENDING') AS pending_returns,
                   (SELECT COUNT(*) FROM device_repair_report rr
                     WHERE rr.asset_device_id = b.asset_device_id AND rr.status != 'COMPLETED') AS open_reports,
                   d.restrict_flag AS restrict_flag, l.enabled AS lab_enabled,
                   mm.enabled AS model_enabled, c.enabled AS category_enabled
              FROM asset_borrow b
              JOIN device_apply_item i ON i.id = b.device_apply_item_id
              JOIN device_apply a ON a.id = i.device_apply_id
              JOIN asset_device d ON d.id = b.asset_device_id
              JOIN sys_lab l ON l.id = d.lab_id
              JOIN sys_device_model mm ON mm.id = d.device_model_id
              JOIN sys_device_category c ON c.id = mm.device_category_id
              JOIN sys_user bu ON bu.id = b.borrower_id
              LEFT JOIN sys_user lu ON lu.id = b.borrowed_by
              LEFT JOIN sys_device_model m ON m.id = d.device_model_id
              LEFT JOIN device_return r ON r.borrow_id = b.id
            """;

    String DERIVED = """
            SELECT v.*,
                   CASE WHEN v.ended_at IS NOT NULL THEN 'RETURNED'
                        WHEN v.return_status = 'PENDING' THEN 'RETURN_PENDING'
                        ELSE 'BORROWED' END AS state
              FROM (""" + BASE + """
            ) v
            """;

    String FILTER = """
            <where>
              <if test="scopeBorrowerId != null">AND v.borrower_id = #{scopeBorrowerId}</if>
              <if test="scopeLabId != null">AND v.lab_id = #{scopeLabId}</if>
              <if test="keyword != null">AND (v.apply_no LIKE CONCAT('%', #{keyword}, '%')
                                            OR v.asset_no LIKE CONCAT('%', #{keyword}, '%'))</if>
              <if test="labId != null">AND v.lab_id = #{labId}</if>
              <if test="deviceId != null">AND v.device_id = #{deviceId}</if>
              <if test="state != null">AND v.state = #{state}</if>
            </where>
            """;

    String SEARCH_SQL = "<script>SELECT v.* FROM (" + DERIVED + ") v" + FILTER
            + " ORDER BY v.borrowed_at DESC, v.id DESC LIMIT #{offset}, #{limit}</script>";

    String COUNT_SQL = "<script>SELECT COUNT(*) FROM (" + DERIVED + ") v" + FILTER + "</script>";

    String FIND_SQL = "<script>SELECT v.* FROM (" + DERIVED + ") v WHERE v.id = #{id}</script>";

    @Select(SEARCH_SQL)
    List<BorrowRow> search(@Param("scopeBorrowerId") Long scopeBorrowerId,
                           @Param("scopeLabId") Long scopeLabId,
                           @Param("keyword") String keyword,
                           @Param("labId") Long labId,
                           @Param("deviceId") Long deviceId,
                           @Param("state") String state,
                           @Param("offset") int offset,
                           @Param("limit") int limit);

    @Select(COUNT_SQL)
    long count(@Param("scopeBorrowerId") Long scopeBorrowerId,
               @Param("scopeLabId") Long scopeLabId,
               @Param("keyword") String keyword,
               @Param("labId") Long labId,
               @Param("deviceId") Long deviceId,
               @Param("state") String state);

    @Select(FIND_SQL)
    BorrowRow find(@Param("id") long id);
}
