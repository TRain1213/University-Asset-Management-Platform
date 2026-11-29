package com.labasset.inbound;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.labasset.apply.PersonView;

import java.util.List;

/**
 * 入库单（E16 + E17）。
 *
 * <p>status 只有 POSTED：本版入库立即全额入账，不存在草稿或入库审批。
 * remark/source 可为空但键必在，统一用 ALWAYS 序列化，避免前端拿不到空字段。
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record InboundOrderView(String id,
                               String orderNo,
                               String labId,
                               String labNameSnapshot,
                               String status,
                               String source,
                               String remark,
                               PersonView operator,
                               String eventAt,
                               List<InboundItemView> items) {
}