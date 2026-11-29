package com.labasset.consumable;

import com.labasset.account.entity.SysLab;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.common.Times;
import static com.labasset.common.Strings.blankToNull;
import com.labasset.lab.LabService;
import com.labasset.masterdata.entity.Consumable;
import com.labasset.masterdata.entity.LedgerEntry;
import com.labasset.masterdata.entity.SysConsumableCategory;
import com.labasset.masterdata.mapper.ConsumableMapper;
import com.labasset.masterdata.mapper.LedgerEntryMapper;
import com.labasset.masterdata.mapper.SysConsumableCategoryMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 耗材资料与阈值维护（S32，API-068—072）。
 *
 * <p>范围：USER 只看「启用实验室的启用品目」（公开目录），ASSET_ADMIN 限本人实验室且可维护，
 * SYSTEM_ADMIN 全量只读。越界一律 404，不区分「不存在」与「不在你范围」。
 *
 * <p>单位锁定按契约走「存在任一申请明细或出入库事实即永久锁定，库存回 0 也不解」，锁后按当前读判断，
 * 不做任何换算；规格与类别归属同样由业务历史冻结。
 */
@Service
public class ConsumableService {

    private static final int MAX_SIZE = 100;

    private final ConsumableMapper consumableMapper;
    private final ConsumableReadMapper readMapper;
    private final LedgerEntryMapper ledgerEntryMapper;
    private final SysConsumableCategoryMapper categoryMapper;
    private final SysLabMapper labMapper;
    private final LabService labService;

    public ConsumableService(ConsumableMapper consumableMapper,
                             ConsumableReadMapper readMapper,
                             LedgerEntryMapper ledgerEntryMapper,
                             SysConsumableCategoryMapper categoryMapper,
                             SysLabMapper labMapper,
                             LabService labService) {
        this.consumableMapper = consumableMapper;
        this.readMapper = readMapper;
        this.ledgerEntryMapper = ledgerEntryMapper;
        this.categoryMapper = categoryMapper;
        this.labMapper = labMapper;
        this.labService = labService;
    }

    public ConsumablePageView list(AccessScope scope, ConsumableQuery query, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        String keyword = blankToNull(query.q());
        if (keyword != null && keyword.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "关键词最多 100 个字符");
        }
        Long labId = parseId(query.labId(), "labId");
        Long consumableId = parseId(query.consumableId(), "consumableId");
        Long categoryId = parseId(query.consumableCategoryId(), "consumableCategoryId");
        Boolean warningLow = parseWarning(query.warningState());
        Integer enabled = parseEnabledFilter(query.status());

        Long scopeLabId = null;
        boolean userVisibleOnly = false;
        if (isUser(scope)) {
            userVisibleOnly = true;
            // USER 的 status 筛选不扩权：传 DISABLED 也只是空集，不会看到停用品目
            enabled = 1;
            if (labId != null) {
                scopeLabId = labId;
            }
        } else if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
            if (labId != null && !labId.equals(scopeLabId)) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "实验室不存在");
            }
        } else {
            scopeLabId = labId;
        }

        long total = readMapper.countSearch(scopeLabId, userVisibleOnly, keyword, labId, consumableId,
                categoryId, warningLow, enabled);
        long offset = (long) (safePage - 1) * safeSize;
        List<ConsumableRow> rows = total == 0
                ? List.of()
                : readMapper.search(scopeLabId, userVisibleOnly, keyword, labId, consumableId,
                categoryId, warningLow, enabled, (int) offset, safeSize);
        List<ConsumableView> items = new ArrayList<>(rows.size());
        for (ConsumableRow row : rows) {
            items.add(toView(row));
        }
        return ConsumablePageView.of(items, safePage, safeSize, total);
    }

    public ConsumableView get(AccessScope scope, long consumableId) {
        ConsumableRow row = readVisible(scope, consumableId);
        return toView(row);
    }

    @Transactional
    public ConsumableView create(AccessScope scope, ConsumableCreateRequest body) {
        long labId = requireOwnLab(scope);
        // 与停用共用同一把实验室行锁：先持锁的赢，停用后提交的创建被拒
        labService.lockEnabledForNewBusiness(labId);
        long categoryId = parseRequiredId(body.consumableCategoryId(), "consumableCategoryId");
        requireUsableCategory(categoryId);
        if (consumableMapper.countByItemCode(body.code().trim()) > 0) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "耗材编号已存在");
        }

        Consumable entity = new Consumable();
        entity.setItemCode(body.code().trim());
        entity.setName(body.name().trim());
        entity.setLabId(labId);
        entity.setConsumableCategoryId(categoryId);
        entity.setSpecification(body.specification().trim());
        entity.setUnit(body.unit().trim());
        entity.setStock(0L);
        entity.setWarningThreshold(body.warningThreshold());
        entity.setEnabled(parseStatus(body.status()));
        entity.setRemark(blankToNull(body.remark()));
        entity.setCreatedBy(scope.userId());
        try {
            consumableMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "耗材编号已存在");
        }

        LedgerEntry ledger = new LedgerEntry();
        ledger.setConsumableId(entity.getId());
        ledger.setRemark("耗材建档自动建账");
        ledger.setMaintainedBy(scope.userId());
        ledger.setMaintainedAt(LocalDateTime.now(ZoneOffset.UTC));
        ledgerEntryMapper.insert(ledger);

        return toView(readVisible(scope, entity.getId()));
    }

    @Transactional
    public ConsumableView update(AccessScope scope, long consumableId, ConsumableUpdateRequest body) {
        requireManage(scope);
        ConsumableRow before = readVisible(scope, consumableId);
        // 统一锁序：实验室行 → 品目行；这里只锁不判 enabled，允许在停用实验室里修资料
        SysLab lab = labMapper.selectByIdForUpdate(before.getLabId());
        if (lab == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "耗材不存在");
        }
        Consumable current = consumableMapper.selectByIdForUpdate(consumableId);
        if (current == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "耗材不存在");
        }

        long categoryId = parseRequiredId(body.consumableCategoryId(), "consumableCategoryId");
        long facts = readMapper.countDocumentFacts(consumableId);
        boolean unitChanged = !current.getUnit().equals(body.unit().trim());
        boolean specChanged = !current.getSpecification().equals(body.specification().trim());
        boolean categoryChanged = !current.getConsumableCategoryId().equals(categoryId);

        if (unitChanged && facts > 0) {
            throw new BusinessException(ErrorCode.UNIT_HISTORY_LOCKED,
                    "该品目已有申请或出入库记录，单位不可修改；如需换算单位请另建品目");
        }
        if ((specChanged || categoryChanged) && facts > 0) {
            throw new BusinessException(ErrorCode.IMMUTABLE_HISTORY,
                    "该品目已有申请或出入库记录，规格与类别归属不可修改");
        }
        if (categoryChanged) {
            requireUsableCategory(categoryId);
        }

        consumableMapper.updateFields(consumableId, body.name().trim(), body.specification().trim(),
                body.unit().trim(), categoryId, body.warningThreshold(), parseStatus(body.status()),
                blankToNull(body.remark()));
        return toView(readVisible(scope, consumableId));
    }

    @Transactional
    public void delete(AccessScope scope, long consumableId) {
        requireManage(scope);
        ConsumableRow before = readVisible(scope, consumableId);
        labMapper.selectByIdForUpdate(before.getLabId());
        Consumable current = consumableMapper.selectByIdForUpdate(consumableId);
        if (current == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "耗材不存在");
        }
        if (current.getStock() != null && current.getStock() != 0L) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "库存不为 0，不能删除；请先处理完库存");
        }
        if (readMapper.countBusinessHistory(consumableId) > 0) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS, "已有申请或出入库记录，不能删除；请改用停用");
        }
        ledgerEntryMapper.deleteByConsumableId(consumableId);
        consumableMapper.deleteById(consumableId);
    }

    private ConsumableRow readVisible(AccessScope scope, long consumableId) {
        Long scopeLabId = null;
        boolean userVisibleOnly = false;
        if (isUser(scope)) {
            userVisibleOnly = true;
        } else if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
        }
        ConsumableRow row = readMapper.find(consumableId, scopeLabId, userVisibleOnly);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "耗材不存在");
        }
        return row;
    }

    private long requireOwnLab(AccessScope scope) {
        if (!scope.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有管理员能维护耗材资料");
        }
        if (scope.labId() != null) {
            return scope.labId();
        }
        return labMapper.search(null, 1, null, 0, 1).stream()
                .findFirst()
                .map(SysLab::getId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "暂无可用实验室"));
    }

    private void requireManage(AccessScope scope) {
        if (!scope.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有管理员能维护耗材资料");
        }
    }

    private void requireUsableCategory(long categoryId) {
        SysConsumableCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "耗材类别不存在");
        }
        if (category.getEnabled() == null || category.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "耗材类别已停用，不能挂品目");
        }
    }

    private ConsumableView toView(ConsumableRow row) {
        long stock = row.getStock() == null ? 0L : row.getStock();
        long threshold = row.getWarningThreshold() == null ? 0L : row.getWarningThreshold();
        // R14：stock < threshold 才预警，相等不预警；阈值为空只在异常迁移数据里出现，按 NORMAL 处理
        String warningState = row.getWarningThreshold() != null && stock < threshold ? "LOW" : "NORMAL";
        return new ConsumableView(
                String.valueOf(row.getId()),
                row.getItemCode(),
                row.getName(),
                row.getSpecification(),
                row.getUnit(),
                String.valueOf(row.getLabId()),
                row.getLabName(),
                String.valueOf(row.getConsumableCategoryId()),
                row.getCategoryName(),
                stock,
                threshold,
                warningState,
                row.getEnabled() != null && row.getEnabled() == 1 ? "ENABLED" : "DISABLED",
                row.isUnitLocked(),
                row.getRemark(),
                Times.utc(row.getCreatedAt()),
                Times.utc(row.getUpdatedAt()));
    }

    private static boolean isUser(AccessScope scope) {
        return scope.role() == com.labasset.account.entity.Role.USER;
    }

    private static Boolean parseWarning(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if ("LOW".equals(value)) {
            return Boolean.TRUE;
        }
        if ("NORMAL".equals(value)) {
            return Boolean.FALSE;
        }
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "warningState 只能是 LOW 或 NORMAL");
    }

    private static Integer parseEnabledFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if ("ENABLED".equals(value)) {
            return 1;
        }
        if ("DISABLED".equals(value)) {
            return 0;
        }
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只能是 ENABLED 或 DISABLED");
    }

    private static int parseStatus(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 必填，只能是 ENABLED 或 DISABLED");
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if ("ENABLED".equals(value)) {
            return 1;
        }
        if ("DISABLED".equals(value)) {
            return 0;
        }
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只能是 ENABLED 或 DISABLED");
    }

    private static Long parseId(String raw, String field) {
        return Ids.optionalCompactPositiveId(raw, field);
    }

    private static long parseRequiredId(String raw, String field) {
        Long value = parseId(raw, field);
        if (value == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必填");
        }
        return value;
    }
}