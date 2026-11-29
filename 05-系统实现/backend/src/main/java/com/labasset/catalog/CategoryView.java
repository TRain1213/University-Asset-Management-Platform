package com.labasset.catalog;

import com.labasset.common.Times;

import java.time.LocalDateTime;

/**
 * 分类对外投影（契约 `DeviceCategory` / `ConsumableCategory`，两者结构相同）。
 *
 * <p>顺序与契约一致；{@code @JsonInclude(ALWAYS)} 保住 remark 的 null —— 全局是 non_null，
 * 不加会把「可空」的键直接吞掉，前端拿到的是缺字段。
 */
@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
public record CategoryView(String id, String name, String status, String createdAt, String updatedAt,
                           String code, String remark) {

    public static CategoryView of(CategoryRow row) {
        return new CategoryView(
                String.valueOf(row.id()),
                row.name(),
                row.enabled() == 1 ? "ENABLED" : "DISABLED",
                Times.utc(row.createdAt()),
                Times.utc(row.updatedAt()),
                row.code(),
                row.remark());
    }
}
