package com.labasset.stats;

import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Instants;
import com.labasset.common.Times;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 按品目单位的实际领用统计（S40 / API-091，对应 P28）。
 *
 * <p>三条硬口径：
 * <ol>
 *   <li>只计<strong>真实发放</strong>：数据源是发放明细，且单据状态恒为 `POSTED`；申请与审核不算领用。</li>
 *   <li>区间是半开区间 `[startAt, endAt)`，两个参数必须成对出现且 `startAt &lt; endAt`（否则 422）。</li>
 *   <li>行按品目分组，单位不同的两行绝不合并；结果数量超过上限时**报错要求缩小范围**，不静默截断。</li>
 * </ol>
 */
@Service
public class ItemStatsService {

    private static final Pattern ID = Pattern.compile("^[1-9][0-9]{0,18}$");

    private final StatsMapper statsMapper;

    @Value("${labasset.stats.max-rows:500}")
    private int maxRows;

    public ItemStatsService(StatsMapper statsMapper) {
        this.statsMapper = statsMapper;
    }

    public ItemStatsView items(AccessScope scope, String startAt, String endAt,
                               String labId, String consumableId, String categoryId) {
        Long scopeLabId;
        if (scope.isSystemAdmin()) {
            scopeLabId = null;
        } else if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
        } else {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员没有领用统计权限");
        }

        if (startAt == null || startAt.isBlank() || endAt == null || endAt.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "startAt 与 endAt 必须成对提供");
        }
        LocalDateTime from = Instants.parseUtc(startAt, "startAt");
        LocalDateTime to = Instants.parseUtc(endAt, "endAt");
        if (!from.isBefore(to)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "startAt 必须早于 endAt");
        }

        List<ItemStatsRow> rows = statsMapper.sumIssued(from, to, scopeLabId,
                idOrNull(labId, "labId"), idOrNull(consumableId, "consumableId"), idOrNull(categoryId, "categoryId"));
        if (rows.size() > maxRows) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "结果超过 " + maxRows + " 行，请缩小实验室/类别或区间范围");
        }

        List<ItemStatsItemView> items = new ArrayList<>(rows.size());
        for (ItemStatsRow row : rows) {
            items.add(new ItemStatsItemView(row.getConsumableId(), row.getName(), row.getSpecification(), row.getUnit(),
                    row.getLabId() == null ? 0 : row.getLabId(), row.getLabNameSnapshot(),
                    row.getCategoryId() == null ? 0 : row.getCategoryId(), row.getCategoryNameSnapshot(),
                    row.getCurrentStock() == null ? 0 : row.getCurrentStock(),
                    row.getDetailRowCount() == null ? 0 : row.getDetailRowCount(),
                    row.getIssuedQuantity() == null ? 0 : row.getIssuedQuantity(),
                    "/api/v1/issue-items"));
        }
        return new ItemStatsView(Times.utc(LocalDateTime.now(ZoneOffset.UTC)),
                Times.utc(from), Times.utc(to), items);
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