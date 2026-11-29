package com.labasset.consume;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;
import java.util.List;

/**
 * 发放单视图（契约 `IssueOrder`）。
 *
 * <p>status 恒为 POSTED（事实派生，E18 没有状态列）；领用人取头部快照，发放人取当前会话显示名；
 * eventAt 映射 issued_at。USER 只能看到本人领用单。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record IssueOrderView(String id,
                             String orderNo,
                             String applyId,
                             String applyNo,
                             String labId,
                             String labNameSnapshot,
                             String status,
                             PersonView recipient,
                             PersonView issuer,
                             String eventAt,
                             String remark,
                             String purpose,
                             Long beforeStock,
                             Long afterStock,
                             List<IssueItemView> items) {
}