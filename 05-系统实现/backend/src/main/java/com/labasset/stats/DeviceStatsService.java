package com.labasset.stats;

import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Times;
import com.labasset.device.DeviceMapper;
import com.labasset.device.DeviceStatusCount;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 设备状态分布统计（S39 / R15）。
 *
 * <p>六桶由 {@code DeviceMapper.DERIVED} 的 CASE 一次算定（与详情页同一套规则），这里只按
 * `display_status` 分组计数；同一台设备只可能落进一个桶，所以「六桶之和 = 范围内设备总数」
 * 是可验证的恒等式——服务端自己也算一遍总数，对不上就报内部错误，而不是悄悄返回一个自相矛盾的分布。
 */
@Service
public class DeviceStatsService {

    /** 契约固定六个桶，顺序固定（前端卡片按这个顺序摆）。 */
    public static final List<String> BUCKETS = List.of(
            "AVAILABLE", "REPAIRING", "BORROWED", "BORROWED_REPAIRING", "RETURN_PENDING", "RETURN_PENDING_REPAIRING");

    private static final Pattern ID = Pattern.compile("^[1-9][0-9]{0,18}$");

    private final DeviceMapper deviceMapper;

    public DeviceStatsService(DeviceMapper deviceMapper) {
        this.deviceMapper = deviceMapper;
    }

    public DeviceStatsView devices(AccessScope scope, String labId, String deviceCategoryId) {
        Long scopeLabId;
        if (scope.isSystemAdmin()) {
            scopeLabId = null;
        } else if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
        } else {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员没有设备统计权限");
        }
        Long labFilter = idOrNull(labId, "labId");
        Long categoryFilter = idOrNull(deviceCategoryId, "deviceCategoryId");

        List<DeviceStatusCount> rows = deviceMapper.countByDisplayStatus(scopeLabId, labFilter, categoryFilter);
        Map<String, Long> counts = new HashMap<>();
        for (DeviceStatusCount row : rows) {
            counts.put(row.getDisplayStatus(), row.getTotal() == null ? 0 : row.getTotal());
        }
        long counted = counts.values().stream().mapToLong(Long::longValue).sum();
        long total = deviceMapper.countInScope(scopeLabId, labFilter, categoryFilter);
        if (counted != total) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR,
                    "设备状态分布自检失败：六桶合计 " + counted + " 与设备总数 " + total + " 不一致");
        }

        List<DeviceStatsBucketView> buckets = new ArrayList<>(BUCKETS.size());
        for (String bucket : BUCKETS) {
            buckets.add(new DeviceStatsBucketView(bucket, counts.getOrDefault(bucket, 0L),
                    "/api/v1/devices", labFilter, categoryFilter));
        }
        return new DeviceStatsView(Times.utc(LocalDateTime.now(ZoneOffset.UTC)), total, buckets);
    }

    private Long idOrNull(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (!ID.matcher(value).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是十进制 ID 字符串");
        }
        return Long.valueOf(value);
    }
}