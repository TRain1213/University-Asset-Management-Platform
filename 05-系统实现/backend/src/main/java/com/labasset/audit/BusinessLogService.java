package com.labasset.audit;

import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.common.Times;
import static com.labasset.common.Strings.blankToNull;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 受限业务日志查询（S17 / API-093）。
 *
 * 范围规则来自契约：SYSTEM_ADMIN 看全部；ASSET_ADMIN 只看本实验室事件加全局分类事件，
 * 人员与权限事件一律不给（那是「谁被提成了管理员」这类信息，不该由资产管理员看到）。
 * 时间窗必须给半开区间 [startAt, endAt)，不给就 400，避免「全表扫一遍」这种查法。
 */
@Service
public class BusinessLogService {

    private static final int MAX_SIZE = 100;
    private static final Set<String> RESOURCE_TYPES = Set.of(
            "USER", "LAB", "DEVICE_CATEGORY", "CONSUMABLE_CATEGORY", "DEVICE_MODEL", "DEVICE",
            "DEVICE_APPLY", "BORROW", "DEVICE_RETURN", "REPAIR_REPORT", "REPAIR_RECORD",
            "CONSUMABLE", "CONSUMABLE_APPLY", "INBOUND_ORDER", "ISSUE_ORDER", "LEDGER");
    private static final Set<String> GLOBAL_TYPES = Set.of("DEVICE_CATEGORY", "CONSUMABLE_CATEGORY", "DEVICE_MODEL");

    private final AuditLogMapper mapper;

    public BusinessLogService(AuditLogMapper mapper) {
        this.mapper = mapper;
    }

    public BusinessLogPageView list(AccessScope scope, int page, int size, String q,
                                    String startAt, String endAt, String labId,
                                    String resourceType, String resourceId) {
        if (size > MAX_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "每页最多 " + MAX_SIZE + " 条");
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.max(size, 1);
        LocalDateTime from = parseInstant(startAt, "startAt");
        LocalDateTime to = parseInstant(endAt, "endAt");
        if (!from.isBefore(to)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "startAt 必须早于 endAt");
        }
        String type = blankToNull(resourceType);
        if (type != null) {
            type = type.trim().toUpperCase();
            if (!RESOURCE_TYPES.contains(type)) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "未知的资源类型：" + resourceType);
            }
        }
        Long labFilter = parseId(labId);
        Long objectFilter = parseId(resourceId);
        String keyword = blankToNull(q);
        Long scopeLabId = scope.isAdmin() ? null : scope.labId();
        boolean excludeUser = scope.isAssetAdmin();

        long total = mapper.countSearch(from, to, keyword, labFilter, type, objectFilter, scopeLabId, excludeUser);
        List<BizLogRow> rows = mapper.search(from, to, keyword, labFilter, type, objectFilter, scopeLabId, excludeUser,
                (safePage - 1) * safeSize, safeSize);
        List<BusinessLogView> items = new ArrayList<>(rows.size());
        for (BizLogRow row : rows) {
            items.add(BusinessLogView.of(row, Times.utc(row.eventAt())));
        }
        return BusinessLogPageView.of(items, safePage, safeSize, total);
    }

    private LocalDateTime parseInstant(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, field + " 必填");
        }
        try {
            return OffsetDateTime.parse(raw.trim()).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException bad) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, field + " 必须是带时区的 ISO8601 时刻");
        }
    }

    private Long parseId(String raw) {
        return Ids.optionalPositiveDigitId(raw);
    }
}
