package com.labasset.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.audit.AuditLog;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.device.DeviceAvailability;
import com.labasset.masterdata.entity.LedgerEntry;
import com.labasset.masterdata.mapper.LedgerEntryMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 台账条目维护（S37）。
 *
 * <p>三步纪律：
 * <ol>
 *   <li><b>只改两个字段</b>：责任人与台账备注。保管位置、在用状态、库存都来自目标资产的主数据与业务事实，
 *       台账页里只读引用，接口也不接受这些字段（传了就 422）。</li>
 *   <li><b>不动业务对象</b>：维护台账既不写设备状态，也不改耗材库存；台账不是第二套余额。</li>
 *   <li><b>范围按台账指向的实验室</b>：设备台账看设备的 lab，耗材台账看品目的 lab；越界按 404，不泄露存在性。</li>
 * </ol>
 */
@Service
public class LedgerService {

    private static final Pattern ID = Pattern.compile("^[1-9][0-9]{0,18}$");
    private static final int MAX_REMARK = 500;
    private static final long MAX_PAGE_SIZE = 100;
    private static final Set<String> WRITABLE = Set.of("keeperId", "remark");

    private final LedgerReadMapper readMapper;
    private final LedgerEntryMapper ledgerMapper;
    private final SysLabMapper labMapper;
    private final SysUserMapper userMapper;
    private final AuditLog auditLog;

    public LedgerService(LedgerReadMapper readMapper,
                         LedgerEntryMapper ledgerMapper,
                         SysLabMapper labMapper,
                         SysUserMapper userMapper,
                         AuditLog auditLog) {
        this.readMapper = readMapper;
        this.ledgerMapper = ledgerMapper;
        this.labMapper = labMapper;
        this.userMapper = userMapper;
        this.auditLog = auditLog;
    }

    public LedgerEntryPageView list(AccessScope scope, LedgerQuery query, long page, long size) {
        Long scopeLabId = scopeLab(scope);
        String keyword = text(query.q(), 100, "q");
        String assetType = assetTypeFilter(query.assetType());
        Long labId = idOrNull(query.labId(), "labId");
        Long categoryId = idOrNull(query.categoryId(), "categoryId");

        long offset = (page - 1) * size;
        List<LedgerEntryRow> rows = readMapper.search(scopeLabId, labId, keyword, assetType, categoryId, offset, size);
        long total = readMapper.count(scopeLabId, labId, keyword, assetType, categoryId);
        List<LedgerEntryView> items = new ArrayList<>(rows.size());
        for (LedgerEntryRow row : rows) {
            items.add(toView(row));
        }
        return LedgerEntryView.page(items, page, size, total);
    }

    public LedgerEntryView get(AccessScope scope, long entryId) {
        LedgerEntryRow row = readMapper.find(entryId);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "台账条目不存在");
        }
        Long scopeLabId = scopeLab(scope);
        if (scopeLabId != null && !scopeLabId.equals(row.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "台账条目不存在");
        }
        return toView(row);
    }

    /**
     * 维护责任人与台账备注。锁序：实验室行 → 台账行（与业务侧「实验室行在前」保持一致），
     * 锁后再重读一次投影，越界或已消失一律 404。
     */
    @Transactional
    public LedgerEntryView update(AccessScope scope, long entryId, JsonNode body, String requestId) {
        if (!scope.isAssetAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有资产管理员可以维护台账");
        }
        if (scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
        }
        UpdateCommand command = parse(body);

        LedgerEntryRow probe = readMapper.find(entryId);
        if (probe == null || !scope.labId().equals(probe.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "台账条目不存在");
        }
        SysLab lab = labMapper.selectByIdForUpdate(probe.getLabId());
        if (lab == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "台账条目不存在");
        }
        if (lab.getEnabled() == null || lab.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "实验室已停用，不能维护台账");
        }
        LedgerEntry locked = ledgerMapper.selectByIdForUpdate(entryId);
        if (locked == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "台账条目不存在");
        }

        LedgerEntryRow before = readMapper.find(entryId);
        if (before == null || !scope.labId().equals(before.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "台账条目不存在");
        }
        if (command.keeperId() != null) {
            requireKeeperInLab(command.keeperId(), before.getLabId());
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ledgerMapper.updateKeeperAndRemark(entryId, command.keeperId(), command.remark(), scope.userId(), now);

        auditLog.record(scope, requestId, "LEDGER_UPDATED", "LEDGER", entryId, label(before),
                before.getLabId(), "更新台账条目：" + changedSummary(before, command),
                keeperRemark(before.getResponsibleUserId(), before.getRemark()),
                keeperRemark(command.keeperId(), command.remark()));

        return toView(readMapper.find(entryId));
    }

    private void requireKeeperInLab(long keeperId, long labId) {
        SysUser keeper = userMapper.selectById(keeperId);
        if (keeper == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "责任人不存在");
        }
        if (keeper.getLabId() == null || keeper.getLabId() != labId) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "责任人不在本实验室");
        }
        if (keeper.getEnabled() == null || keeper.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "责任人已停用");
        }
    }

    private Long scopeLab(AccessScope scope) {
        if (scope.isSystemAdmin()) {
            return null;
        }
        if (!scope.isAssetAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员没有台账权限");
        }
        if (scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
        }
        return scope.labId();
    }

    private String assetTypeFilter(String raw) {
        String value = text(raw, 16, "assetType");
        if (value == null) {
            return null;
        }
        if (!"DEVICE".equals(value) && !"CONSUMABLE".equals(value)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "assetType 只能是 DEVICE 或 CONSUMABLE");
        }
        return value;
    }

    private UpdateCommand parse(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "请求体必须是 JSON 对象");
        }
        Iterator<String> names = body.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!WRITABLE.contains(name)) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "存在未知字段：" + name);
            }
        }
        if (!body.has("keeperId")) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "缺少字段：keeperId（没有责任人时传 null）");
        }
        if (!body.has("remark")) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "缺少字段：remark（没有备注时传 null）");
        }

        Long keeperId = null;
        JsonNode keeper = body.get("keeperId");
        if (!keeper.isNull()) {
            if (!keeper.isTextual() || !ID.matcher(keeper.asText()).matches()) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "keeperId 必须是十进制 ID 字符串或 null");
            }
            keeperId = Long.valueOf(keeper.asText());
        }

        String remark = null;
        JsonNode remarkNode = body.get("remark");
        if (!remarkNode.isNull()) {
            if (!remarkNode.isTextual()) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "remark 必须是字符串或 null");
            }
            String trimmed = remarkNode.asText().trim();
            if (trimmed.isEmpty()) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "remark 不能是空字符串（要清空请传 null）");
            }
            if (trimmed.length() > MAX_REMARK) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "remark 最多 " + MAX_REMARK + " 个字符");
            }
            remark = trimmed;
        }
        return new UpdateCommand(keeperId, remark);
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

    private String label(LedgerEntryRow row) {
        if (row.getAssetDeviceId() != null) {
            return row.getAssetNo() + " / " + row.getDeviceName();
        }
        return row.getItemCode() + " / " + row.getConsumableName();
    }

    private String changedSummary(LedgerEntryRow before, UpdateCommand command) {
        List<String> parts = new ArrayList<>(2);
        if (!same(before.getResponsibleUserId(), command.keeperId())) {
            parts.add("责任人 " + name(before.getResponsibleUserId(), before.getKeeperName())
                    + " → " + name(command.keeperId(), null));
        }
        if (!same(before.getRemark(), command.remark())) {
            parts.add("备注已更新");
        }
        return parts.isEmpty() ? "提交值与现状一致，未产生变化" : String.join("；", parts);
    }

    private Map<String, Object> keeperRemark(Long keeperId, String remark) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("keeperId", keeperId);
        map.put("remark", remark);
        return map;
    }

    private String name(Long userId, String displayName) {
        if (userId == null) {
            return "（未指定）";
        }
        return displayName == null ? "#" + userId : displayName;
    }

    private boolean same(Object left, Object right) {
        return left == null ? right == null : left.equals(right);
    }

    private LedgerEntryView toView(LedgerEntryRow row) {
        LedgerEntryView.KeeperView keeper = row.getResponsibleUserId() == null ? null
                : new LedgerEntryView.KeeperView(row.getResponsibleUserId(),
                        row.getKeeperName() == null ? "#" + row.getResponsibleUserId() : row.getKeeperName());

        LedgerEntryView.DevicePart device = null;
        if (row.getAssetDeviceId() != null) {
            DeviceAvailability availability = new DeviceAvailability(
                    intOf(row.getActiveBorrows()), intOf(row.getPendingReturns()), intOf(row.getOpenReports()),
                    intOf(row.getRestrictFlag()),
                    intOf(row.getLabEnabled()) == 1, intOf(row.getModelEnabled()) == 1,
                    intOf(row.getCategoryEnabled()) == 1);
            device = new LedgerEntryView.DevicePart(
                    row.getAssetDeviceId(), row.getAssetNo(), row.getDeviceName(), row.getLabId(), row.getLabName(),
                    row.getDeviceCategoryId(), row.getDeviceCategoryName(), row.getDeviceModelId(), row.getModelName(),
                    row.getStorageLocation(), row.getDeviceRemark(),
                    utc(row.getDeviceCreatedAt()), utc(row.getDeviceUpdatedAt()),
                    availability.borrowState(), availability.repairRestricted(), availability.canBorrow(),
                    availability.displayStatus(), utc(row.getAcquiredAt()), row.getSerialNo());
        }

        LedgerEntryView.ConsumablePart consumable = null;
        if (row.getConsumableId() != null) {
            long stock = row.getStock() == null ? 0 : row.getStock();
            long threshold = row.getWarningThreshold() == null ? 0 : row.getWarningThreshold();
            consumable = new LedgerEntryView.ConsumablePart(
                    row.getConsumableId(), row.getItemCode(), row.getConsumableName(), row.getSpecification(),
                    row.getUnit(), row.getLabId(), row.getLabName(), row.getConsumableCategoryId(),
                    row.getConsumableCategoryName(), stock, threshold,
                    stock < threshold ? "LOW" : "NORMAL",
                    row.getConsumableRemark(), utc(row.getConsumableCreatedAt()), utc(row.getConsumableUpdatedAt()),
                    intOf(row.getConsumableStatus()) == 1 ? "ENABLED" : "DISABLED");
        }

        return new LedgerEntryView(row.getId(), row.assetType(), row.getAssetDeviceId(), row.getConsumableId(),
                row.getLabId() == null ? 0 : row.getLabId(), keeper, row.getRemark(), device, consumable,
                utc(row.getMaintainedAt()));
    }

    private static int intOf(Integer value) {
        return value == null ? 0 : value;
    }

    private static String utc(LocalDateTime value) {
        return value == null ? null : com.labasset.common.Times.utc(value);
    }

    private record UpdateCommand(Long keeperId, String remark) {
    }
}