package com.labasset.device;

import com.labasset.masterdata.entity.AssetDevice;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 设备列表与详情的读模型（S18）。
 *
 * <p>展示态与可借标记由同一段 SQL 计算，三层嵌套各管一件事：
 * <ol>
 *   <li>{@link #BASE}：把设备、实验室、型号、类别连起来，并用相关子查询数三件事——未结束借用、未结束借用里的 PENDING 归还单、未闭合报修单。</li>
 *   <li>{@link #DERIVED}：用 CASE 把上面五个原始量折成 {@code borrow_state} / {@code repair_restricted} / {@code display_status} / {@code can_borrow}。</li>
 *   <li>外层按授权范围与筛选条件过滤，再分页。COUNT 复用同一段，因此 total 与 items 恒等。</li>
 * </ol>
 *
 * <p>报修单只要不是 {@code COMPLETED} 就算未闭合（REPORTED 等中间态都算）；{@code restrict_flag} 是报修流程置的冗余标记，
 * 两者取或，任一为真即算受限——宁可多拦一件，不可放出一件带故障的设备。
 */
@Mapper
public interface DeviceMapper {

    String BASE = """
            SELECT d.id, d.asset_no, d.name, d.lab_id, l.name AS lab_name, l.enabled AS lab_enabled,
                   m.device_category_id AS device_category_id, c.name AS category_name, c.enabled AS category_enabled,
                   d.device_model_id, m.name AS model_name, m.enabled AS model_enabled,
                   d.location, d.remark, d.serial_no, d.acquired_at, d.created_at, d.updated_at, d.restrict_flag,
                   (SELECT COUNT(*) FROM asset_borrow b
                     WHERE b.asset_device_id = d.id AND b.ended_at IS NULL) AS active_borrows,
                   (SELECT COUNT(*) FROM device_return r
                      JOIN asset_borrow b2 ON b2.id = r.borrow_id
                     WHERE b2.asset_device_id = d.id AND b2.ended_at IS NULL AND r.status = 'PENDING') AS pending_returns,
                   (SELECT COUNT(*) FROM device_repair_report rr
                     WHERE rr.asset_device_id = d.id AND rr.status != 'COMPLETED') AS open_reports
              FROM asset_device d
              JOIN sys_lab l ON l.id = d.lab_id
              JOIN sys_device_model m ON m.id = d.device_model_id
              JOIN sys_device_category c ON c.id = m.device_category_id
            """;

    String DERIVED = """
            SELECT a.*,
                   CASE WHEN a.pending_returns > 0 THEN 'RETURN_PENDING'
                        WHEN a.active_borrows > 0 THEN 'BORROWED'
                        ELSE 'NONE' END AS borrow_state,
                   CASE WHEN a.open_reports > 0 OR a.restrict_flag = 1 THEN 1 ELSE 0 END AS repair_restricted,
                   CASE WHEN a.pending_returns > 0 AND (a.open_reports > 0 OR a.restrict_flag = 1) THEN 'RETURN_PENDING_REPAIRING'
                        WHEN a.pending_returns > 0 THEN 'RETURN_PENDING'
                        WHEN a.active_borrows > 0 AND (a.open_reports > 0 OR a.restrict_flag = 1) THEN 'BORROWED_REPAIRING'
                        WHEN a.active_borrows > 0 THEN 'BORROWED'
                        WHEN a.open_reports > 0 OR a.restrict_flag = 1 THEN 'REPAIRING'
                        ELSE 'AVAILABLE' END AS display_status,
                   CASE WHEN a.active_borrows = 0 AND a.open_reports = 0 AND a.restrict_flag = 0
                             AND a.lab_enabled = 1 AND a.model_enabled = 1 AND a.category_enabled = 1
                        THEN 1 ELSE 0 END AS can_borrow
              FROM (""" + BASE + """
            ) a
            """;

    String FILTER = """
            <where>
              <if test="scopeLabId != null">AND v.lab_id = #{scopeLabId}</if>
              <if test="userVisibleOnly">AND v.lab_enabled = 1</if>
              <if test="keyword != null">AND (v.asset_no LIKE CONCAT('%', #{keyword}, '%') OR v.name LIKE CONCAT('%', #{keyword}, '%'))</if>
              <if test="labId != null">AND v.lab_id = #{labId}</if>
              <if test="deviceCategoryId != null">AND v.device_category_id = #{deviceCategoryId}</if>
              <if test="deviceModelId != null">AND v.device_model_id = #{deviceModelId}</if>
              <if test="storageLocation != null">AND v.location = #{storageLocation}</if>
              <if test="displayStatus != null">AND v.display_status = #{displayStatus}</if>
              <if test="canBorrow != null">AND v.can_borrow = #{canBorrow}</if>
            </where>
            """;

    /**
     * S39 统计用的过滤：只按授权范围、实验室、类别收窄，**不带** displayStatus/canBorrow ——
     * 统计要的是「范围内每个桶各多少件」，不是某一种状态。
     */
    String STATS_FILTER = """
            <where>
              <if test="scopeLabId != null">AND v.lab_id = #{scopeLabId}</if>
              <if test="labId != null">AND v.lab_id = #{labId}</if>
              <if test="deviceCategoryId != null">AND v.device_category_id = #{deviceCategoryId}</if>
            </where>
            """;

    String STATS_SQL = "<script>SELECT v.display_status AS display_status, COUNT(*) AS total FROM ("
            + DERIVED + ") v" + STATS_FILTER + " GROUP BY v.display_status</script>";

    String STATS_TOTAL_SQL = "<script>SELECT COUNT(*) FROM (" + DERIVED + ") v" + STATS_FILTER + "</script>";

    String SEARCH_SQL = "<script>SELECT v.* FROM (" + DERIVED + ") v" + FILTER
            + " ORDER BY v.created_at DESC, v.id DESC LIMIT #{offset}, #{limit}</script>";

    String COUNT_SQL = "<script>SELECT COUNT(*) FROM (" + DERIVED + ") v" + FILTER + "</script>";

    String FIND_SQL = "<script>SELECT v.* FROM (" + DERIVED + ") v"
            + " WHERE v.id = #{id}"
            + "<if test=\"scopeLabId != null\"> AND v.lab_id = #{scopeLabId}</if>"
            + "<if test=\"userVisibleOnly\"> AND v.lab_enabled = 1</if>"
            + "</script>";

    @Select(SEARCH_SQL)
    List<DeviceRow> search(@Param("keyword") String keyword,
                           @Param("labId") Long labId,
                           @Param("deviceCategoryId") Long deviceCategoryId,
                           @Param("deviceModelId") Long deviceModelId,
                           @Param("storageLocation") String storageLocation,
                           @Param("displayStatus") String displayStatus,
                           @Param("canBorrow") Boolean canBorrow,
                           @Param("scopeLabId") Long scopeLabId,
                           @Param("userVisibleOnly") boolean userVisibleOnly,
                           @Param("offset") int offset,
                           @Param("limit") int limit);

    @Select(COUNT_SQL)
    long count(@Param("keyword") String keyword,
               @Param("labId") Long labId,
               @Param("deviceCategoryId") Long deviceCategoryId,
               @Param("deviceModelId") Long deviceModelId,
               @Param("storageLocation") String storageLocation,
               @Param("displayStatus") String displayStatus,
               @Param("canBorrow") Boolean canBorrow,
               @Param("scopeLabId") Long scopeLabId,
               @Param("userVisibleOnly") boolean userVisibleOnly);

    @Select(FIND_SQL)
    DeviceRow findVisible(@Param("id") long id,
                          @Param("scopeLabId") Long scopeLabId,
                          @Param("userVisibleOnly") boolean userVisibleOnly);

    /**
     * 跨事实读查询（S20）：一次取回「借用 / 归还 / 报修 / 主数据启用」四个来源的原始量。
     * 只读原始值，判定全在 {@link DeviceAvailability}；列表 SQL 里那段 CASE 必须与它保持一致。
     */
    String FACTS_SQL = """
            SELECT
              (SELECT COUNT(*) FROM asset_borrow b
                WHERE b.asset_device_id = d.id AND b.ended_at IS NULL) AS active_borrows,
              (SELECT COUNT(*) FROM device_return r
                 JOIN asset_borrow b2 ON b2.id = r.borrow_id
                WHERE b2.asset_device_id = d.id AND b2.ended_at IS NULL AND r.status = 'PENDING') AS pending_returns,
              (SELECT COUNT(*) FROM device_repair_report rr
                WHERE rr.asset_device_id = d.id AND rr.status != 'COMPLETED') AS open_reports,
              d.restrict_flag AS restrict_flag,
              l.enabled AS lab_enabled,
              m.enabled AS model_enabled,
              c.enabled AS category_enabled
              FROM asset_device d
              JOIN sys_lab l ON l.id = d.lab_id
              JOIN sys_device_model m ON m.id = d.device_model_id
              JOIN sys_device_category c ON c.id = m.device_category_id
             WHERE d.id = #{id}
            """;

    @Select(FACTS_SQL)
    DeviceFacts selectFacts(@Param("id") long id);

    /**
     * 事务锁内当前读（规避 REPEATABLE READ 旧快照导致「刚报修的设备被借出」）：
     * 对借用表与报修表加 FOR SHARE，强制读取最新已提交记录。
     */
    @Select("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = #{id} AND ended_at IS NULL FOR SHARE")
    int countActiveBorrowsCurrent(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = #{id} AND status != 'COMPLETED' FOR SHARE")
    int countOpenReportsCurrent(@Param("id") long id);

    @Select("SELECT d.restrict_flag AS restrict_flag, l.enabled AS lab_enabled, "
            + "m.enabled AS model_enabled, c.enabled AS category_enabled "
            + "FROM asset_device d "
            + "JOIN sys_lab l ON l.id = d.lab_id "
            + "JOIN sys_device_model m ON m.id = d.device_model_id "
            + "JOIN sys_device_category c ON c.id = m.device_category_id "
            + "WHERE d.id = #{id} FOR SHARE")
    DeviceFacts selectFlagsCurrent(@Param("id") long id);

    /** 编辑/删除前先锁这一行，避免两个人同时改同一台设备的型号。 */
    @Select("SELECT id, asset_no, name, lab_id, device_model_id, serial_no, location, restrict_flag, "
            + "acquired_at, remark, created_by, created_at, updated_at FROM asset_device WHERE id = #{id} FOR UPDATE")
    AssetDevice selectByIdForUpdate(@Param("id") long id);

    @Update("UPDATE asset_device SET name = #{name}, device_model_id = #{deviceModelId}, location = #{location}, "
            + "remark = #{remark}, acquired_at = #{acquiredAt}, serial_no = #{serialNo}, updated_at = UTC_TIMESTAMP(6) "
            + "WHERE id = #{id}")
    int updateFields(@Param("id") long id,
                     @Param("name") String name,
                     @Param("deviceModelId") long deviceModelId,
                     @Param("location") String location,
                     @Param("remark") String remark,
                     @Param("acquiredAt") LocalDateTime acquiredAt,
                     @Param("serialNo") String serialNo);

    /** 真实业务历史：申请明细、借用、报修单。自动台账不单独冻结——每台设备都有一条，算进来型号就永远改不了。 */
    @Select("SELECT (SELECT COUNT(*) FROM device_apply_item WHERE asset_device_id = #{id}) "
            + "+ (SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = #{id}) "
            + "+ (SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = #{id})")
    int countBusinessHistory(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = #{id} AND ended_at IS NULL")
    int countActiveBorrows(@Param("id") long id);

    @Select("SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = #{id} AND status != 'COMPLETED'")
    int countOpenReports(@Param("id") long id);

    @Select("SELECT restrict_flag FROM asset_device WHERE id = #{id}")
    Integer selectRestrictFlag(@Param("id") long id);

    @Delete("DELETE FROM asset_device WHERE id = #{id}")
    int deleteById(@Param("id") long id);

    /** S39：范围内每桶各多少件（六桶由 DERIVED 保证互斥，这里只做分组计数）。 */
    @Select(STATS_SQL)
    List<DeviceStatusCount> countByDisplayStatus(@Param("scopeLabId") Long scopeLabId,
                                                 @Param("labId") Long labId,
                                                 @Param("deviceCategoryId") Long deviceCategoryId);

    /** S39：范围内设备总件数，用来核对「六桶之和 = 总数」。 */
    @Select(STATS_TOTAL_SQL)
    long countInScope(@Param("scopeLabId") Long scopeLabId,
                      @Param("labId") Long labId,
                      @Param("deviceCategoryId") Long deviceCategoryId);
}
