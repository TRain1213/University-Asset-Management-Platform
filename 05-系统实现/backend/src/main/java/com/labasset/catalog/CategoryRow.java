package com.labasset.catalog;

import java.time.LocalDateTime;

/**
 * 设备类别与耗材类别在服务层的统一行视图。
 *
 * <p>两张表结构一模一样，只有表名不同。把映射收在各自的 DAO 里，服务层就只用这一种形状，
 * 避免把「同一段逻辑抄两遍」当成「两套独立实现」。
 */
public record CategoryRow(long id, String code, String name, int enabled, String remark,
                          LocalDateTime createdAt, LocalDateTime updatedAt) {
}
