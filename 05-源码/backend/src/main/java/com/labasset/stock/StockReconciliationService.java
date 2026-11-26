package com.labasset.stock;

import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Times;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 台账与库存差异提示（S38 / R21 异常处理）。
 *
 * <p>只读核对：当前库存 vs 历史流水净变动。差不为 0 时**只提示**，不自动改余额、不写流水、不提供冲正；
 * 台账不存第二套余额，所以这里核对的是「耗材主数据库存」与「流水事实」两处。
 */
@Service
public class StockReconciliationService {

    private static final Pattern ID = Pattern.compile("^[1-9][0-9]{0,18}$");
    private static final long MAX_PAGE_SIZE = 100;

    private final StockReconciliationReadMapper readMapper;

    public StockReconciliationService(StockReconciliationReadMapper readMapper) {
        this.readMapper = readMapper;
    }

    public StockReconciliationPageView list(AccessScope scope, String q, String labId, String consumableId,
                                            String matched, long page, long size) {
        if (!scope.isAssetAdmin() && !scope.isSystemAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员没有库存核对权限");
        }
        Long scopeLabId = null;
        if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
        }
        String keyword = text(q, 100, "q");
        Long labFilter = idOrNull(labId, "labId");
        Long consumableFilter = idOrNull(consumableId, "consumableId");
        Boolean matchedFilter = boolOrNull(matched);

        long offset = (page - 1) * size;
        List<StockReconciliationRow> rows = readMapper.search(scopeLabId, labFilter, consumableFilter, keyword,
                matchedFilter, offset, size);
        long total = readMapper.count(scopeLabId, labFilter, consumableFilter, keyword, matchedFilter);

        String asOf = Times.utc(LocalDateTime.now(ZoneOffset.UTC));
        List<StockReconciliationView> items = new ArrayList<>(rows.size());
        for (StockReconciliationRow row : rows) {
            long stock = row.getStock() == null ? 0 : row.getStock();
            long net = row.getLedgerNetChange() == null ? 0 : row.getLedgerNetChange();
            long difference = stock - net;
            items.add(new StockReconciliationView(row.getConsumableId(), row.getLabId(), row.getLabName(),
                    row.getItemCode(), row.getName(), row.getSpecification(), row.getUnit(),
                    stock, net, difference, difference == 0, asOf));
        }
        return StockReconciliationView.page(items, page, size, total);
    }

    public static long parsePositive(String raw, String field, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String value = raw.trim();
        if (!ID.matcher(value).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是正整数");
        }
        long parsed = Long.parseLong(value);
        if (parsed > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 超出范围");
        }
        return parsed;
    }

    public static long parseSize(String raw, long fallback) {
        long size = parsePositive(raw, "size", fallback);
        if (size > MAX_PAGE_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 不能超过 " + MAX_PAGE_SIZE);
        }
        return size;
    }

    private Boolean boolOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "matched 只能是 true 或 false");
    }

    private String text(String raw, int max, String field) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > max) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 最多 " + max + " 个字符");
        }
        return trimmed;
    }

    private Long idOrNull(String raw, String field) {
        String value = text(raw, 19, field);
        if (value == null) {
            return null;
        }
        if (!ID.matcher(value).matches()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是十进制 ID 字符串");
        }
        return Long.valueOf(value);
    }
}