package com.labasset.borrow;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.DeviceSnapView;
import com.labasset.apply.PersonView;

/**
 * 借用记录投影（契约 `Borrow`，S28）。
 *
 * <p>`state` 是这条借用自己的历史状态（BORROWED/RETURN_PENDING/RETURNED）；
 * `borrowState`/`repairRestricted`/`canBorrow`/`displayStatus` 是设备**此刻**的投影——
 * 一台设备还回去以后可能马上又被别人借走，两者不能混成一个字段。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record BorrowView(String id,
                         String applyId,
                         String applyNo,
                         String applyItemId,
                         String labId,
                         DeviceSnapView device,
                         PersonView borrower,
                         PersonView lender,
                         String borrowedAt,
                         String endedAt,
                         String expectedReturnAt,
                         String state,
                         String returnId,
                         String borrowState,
                         boolean repairRestricted,
                         boolean canBorrow,
                         String displayStatus) {
}
