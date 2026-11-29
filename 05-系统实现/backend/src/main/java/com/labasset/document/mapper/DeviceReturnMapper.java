package com.labasset.document.mapper;

import com.labasset.document.entity.DeviceReturn;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

/**
 * `device_return` 的持久化入口（S05 只补数据访问骨架：新增、按主键查、必要的按业务键查）。
 *
 * 业务事务（锁序、幂等、状态推进）不在本接口实现，由 S06 起按施工单逐步加入。
 */
@Mapper
public interface DeviceReturnMapper {

    String COLUMNS = "id, borrow_id, returned_by, submitted_at, status, condition_note, confirmed_by, confirmed_at, confirmation_note, created_at, updated_at";

    @Insert("INSERT INTO device_return (borrow_id, returned_by, submitted_at, status, condition_note, confirmed_by, confirmed_at, confirmation_note) "
            + "VALUES (#{borrowId}, #{returnedBy}, #{submittedAt}, #{status}, #{conditionNote}, #{confirmedBy}, #{confirmedAt}, #{confirmationNote})")
    @Options(useGeneratedKeys = true, keyProperty = "id", keyColumn = "id")
    int insert(DeviceReturn row);

    @Select("SELECT " + COLUMNS + " FROM device_return WHERE id = #{id}")
    DeviceReturn selectById(Long id);

    @Select("SELECT " + COLUMNS + " FROM device_return WHERE borrow_id = #{id}")
    DeviceReturn selectByBorrowId(@org.apache.ibatis.annotations.Param("id") Long id);

    @Select("SELECT " + COLUMNS + " FROM device_return WHERE id = #{id} FOR UPDATE")
    DeviceReturn selectByIdForUpdate(@org.apache.ibatis.annotations.Param("id") Long id);

    @org.apache.ibatis.annotations.Update("UPDATE device_return SET status = 'CONFIRMED', confirmed_by = #{confirmedBy}, "
            + "confirmed_at = #{confirmedAt}, confirmation_note = #{confirmationNote} WHERE id = #{id} AND status = 'PENDING'")
    int confirm(@org.apache.ibatis.annotations.Param("id") Long id,
                @org.apache.ibatis.annotations.Param("confirmedBy") Long confirmedBy,
                @org.apache.ibatis.annotations.Param("confirmedAt") java.time.LocalDateTime confirmedAt,
                @org.apache.ibatis.annotations.Param("confirmationNote") String confirmationNote);
}
