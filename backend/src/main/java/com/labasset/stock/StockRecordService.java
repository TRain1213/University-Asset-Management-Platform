package com.labasset.stock;

import com.labasset.account.entity.Role;
import com.labasset.apply.PersonView;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Instants;
import com.labasset.common.Times;
import com.labasset.inbound.ConsumableSnapView;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 库存出入库流水（S33 起用，API-084）。
 *
 * <p>只读：流水不是可写资源，任何写入都必须由入库/发放事务连带产生。
 * 区间必传成对、左闭右开；USER 不读全量流水（用本人发放单），ASSET_ADMIN 限本实验室，
 * SYSTEM_ADMIN 全量只读。
 */
@Service
public class StockRecordService {

    private static final int MAX_SIZE = 100;

    private final StockRecordReadMapper readMapper;

    public StockRecordService(StockRecordReadMapper readMapper) {
        this.readMapper = readMapper;
    }

    public StockRecordPageView list(AccessScope scope, StockRecordQuery query, int page, int size) {
        if (scope.role() == Role.USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员不查全量库存流水，请用本人发放单");
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        String keyword = blankToNull(query.q());
        if (keyword != null && keyword.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "关键词最多 100 个字符");
        }
        String startRaw = blankToNull(query.startAt());
        String endRaw = blankToNull(query.endAt());
        if (startRaw == null || endRaw == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "startAt 与 endAt 必须成对传入");
        }
        LocalDateTime from = Instants.parseUtc(startRaw, "startAt");
        LocalDateTime to = Instants.parseUtc(endRaw, "endAt");
        if (!from.isBefore(to)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "startAt 必须早于 endAt");
        }

        Long labId = optionalId(query.labId(), "labId");
        Long consumableId = optionalId(query.consumableId(), "consumableId");
        String direction = parseDirection(query.direction());

        Long scopeLabId = null;
        if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
            if (labId != null && !labId.equals(scopeLabId)) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "实验室不存在");
            }
        }

        long total = readMapper.countSearch(scopeLabId, labId, consumableId, direction, keyword, from, to);
        long offset = (long) (safePage - 1) * safeSize;
        List<StockRecordRow> rows = total == 0
                ? List.of()
                : readMapper.search(scopeLabId, labId, consumableId, direction, keyword, from, to,
                (int) offset, safeSize);
        return StockRecordPageView.of(rows.stream().map(this::toView).toList(), safePage, safeSize, total);
    }

    private StockRecordView toView(StockRecordRow row) {
        ConsumableSnapView snapshot = new ConsumableSnapView(
                String.valueOf(row.getConsumableId()),
                row.getItemCode(),
                row.getConsumableName(),
                row.getSpecification(),
                row.getUnit(),
                String.valueOf(row.getCategoryId()),
                row.getCategoryName(),
                String.valueOf(row.getLabId()),
                row.getLabName());
        return new StockRecordView(
                String.valueOf(row.getId()),
                String.valueOf(row.getLabId()),
                snapshot,
                row.getDirection(),
                row.getQuantityDelta(),
                row.getStockBefore(),
                row.getStockAfter(),
                row.getInboundItemId() == null ? null : String.valueOf(row.getInboundItemId()),
                row.getIssueItemId() == null ? null : String.valueOf(row.getIssueItemId()),
                new PersonView(String.valueOf(row.getOperatorId()), row.getOperatorName()),
                Times.utc(row.getOccurredAt()));
    }

    private static String parseDirection(String raw) {
        String value = blankToNull(raw);
        if (value == null) {
            return null;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        if (!"IN".equals(upper) && !"OUT".equals(upper)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "direction 只能是 IN 或 OUT");
        }
        return upper;
    }

    private static Long optionalId(String raw, String field) {
        String value = blankToNull(raw);
        if (value == null) {
            return null;
        }
        if (!value.matches("^[1-9][0-9]{0,18}$")) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是正整数ID");
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 超出可表示范围");
        }
    }

    private static String blankToNull(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}