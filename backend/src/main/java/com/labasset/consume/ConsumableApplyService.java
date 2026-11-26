package com.labasset.consume;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.apply.PersonView;
import com.labasset.apply.ReviewRequest;
import com.labasset.audit.AuditLog;
import com.labasset.auth.AccessScope;
import com.labasset.borrow.BorrowService;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Times;
import com.labasset.document.entity.AuditRecord;
import com.labasset.document.entity.ConsumableApply;
import com.labasset.document.entity.ConsumableApplyItem;
import com.labasset.document.mapper.AuditRecordMapper;
import com.labasset.document.mapper.ConsumableApplyItemMapper;
import com.labasset.document.mapper.ConsumableApplyMapper;
import com.labasset.inbound.ConsumableSnapView;
import com.labasset.lab.LabService;
import com.labasset.masterdata.entity.Consumable;
import com.labasset.masterdata.entity.SysConsumableCategory;
import com.labasset.masterdata.mapper.ConsumableMapper;
import com.labasset.masterdata.mapper.SysConsumableCategoryMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 耗材领用申请（S34）：提交、列表、详情、一级审核。
 *
 * <p>契约边界：提交不扣库不预留；审核只改审核状态与全额批准量，不动库存与流水——
 * 扣库发生在发放（S35）。执行状态与进度都是派生投影，不写第二套状态。
 */
@Service
public class ConsumableApplyService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_APPLY_NO_RETRY = 20;
    private static final Set<String> REVIEW_STATUS = Set.of("PENDING", "APPROVED", "REJECTED");
    private static final Set<String> EXECUTION_STATUS = Set.of("NOT_ISSUED", "ISSUED");
    private static final Set<String> PROGRESS = Set.of("WAIT_REVIEW", "REJECTED", "WAIT_ISSUE", "ISSUED");

    private final ConsumableApplyReadMapper readMapper;
    private final ConsumableApplyMapper headerMapper;
    private final ConsumableApplyItemMapper itemMapper;
    private final AuditRecordMapper auditRecordMapper;
    private final ConsumableMapper consumableMapper;
    private final SysConsumableCategoryMapper categoryMapper;
    private final SysLabMapper labMapper;
    private final SysUserMapper userMapper;
    private final LabService labService;
    private final AuditLog auditLog;

    public ConsumableApplyService(ConsumableApplyReadMapper readMapper,
                                  ConsumableApplyMapper headerMapper,
                                  ConsumableApplyItemMapper itemMapper,
                                  AuditRecordMapper auditRecordMapper,
                                  ConsumableMapper consumableMapper,
                                  SysConsumableCategoryMapper categoryMapper,
                                  SysLabMapper labMapper,
                                  SysUserMapper userMapper,
                                  LabService labService,
                                  AuditLog auditLog) {
        this.readMapper = readMapper;
        this.headerMapper = headerMapper;
        this.itemMapper = itemMapper;
        this.auditRecordMapper = auditRecordMapper;
        this.consumableMapper = consumableMapper;
        this.categoryMapper = categoryMapper;
        this.labMapper = labMapper;
        this.userMapper = userMapper;
        this.labService = labService;
        this.auditLog = auditLog;
    }

    public ConsumableApplyPageView list(AccessScope scope,
                                        String pageRaw,
                                        String sizeRaw,
                                        String q,
                                        String labIdRaw,
                                        String reviewStatusRaw,
                                        String executionStatusRaw,
                                        String progressRaw) {
        long page = page(pageRaw);
        int size = size(sizeRaw);
        Long labId = labIdRaw == null || labIdRaw.isBlank() ? null : BorrowService.parseId(labIdRaw, "labId");
        String reviewStatus = enumeration(reviewStatusRaw, REVIEW_STATUS, "reviewStatus");
        String executionStatus = enumeration(executionStatusRaw, EXECUTION_STATUS, "executionStatus");
        String progress = enumeration(progressRaw, PROGRESS, "progress");
        if (q != null && q.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "关键词 q 最长 100 个字符");
        }

        Long scopeApplicantId = null;
        Long scopeLabId = null;
        if (scope.isSystemAdmin()) {
            // 全量只读
        } else if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室，无法查看领用申请");
            }
            scopeLabId = scope.labId();
        } else {
            scopeApplicantId = scope.userId();
        }

        ConsumableApplyQuery query = new ConsumableApplyQuery(scopeApplicantId, scopeLabId, q, labId,
                reviewStatus, executionStatus, progress, (page - 1) * size, size);
        long total = readMapper.count(query);
        List<ConsumableApplyView> items = total == 0
                ? List.of()
                : readMapper.search(query).stream().map(this::toView).toList();
        return ConsumableApplyPageView.of(items, page, size, total);
    }

    public ConsumableApplyView get(AccessScope scope, String applyIdRaw) {
        long applyId = BorrowService.parseId(applyIdRaw, "applyId");
        ConsumableApplyRow row = readMapper.find(applyId);
        if (row == null || !visible(scope, row)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        return toView(row);
    }

    @Transactional
    public ConsumableApplyView create(AccessScope scope, ConsumableApplyCreateRequest request, String requestId) {
        if (scope.role() != Role.USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有使用人员可以提交耗材领用申请");
        }
        long consumableId = BorrowService.parseId(request.consumableId(), "consumableId");

        Consumable peek = consumableMapper.selectById(consumableId);
        if (peek == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "耗材品目不存在");
        }
        // 锁序：实验室行 → 品目行（与入库一致），锁内重验实验室/品目/类别
        labService.lockEnabledForNewBusiness(peek.getLabId());

        Consumable item = consumableMapper.selectByIdForUpdate(consumableId);
        if (item == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "耗材品目不存在");
        }
        if (item.getEnabled() == null || item.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该耗材品目已停用，不能申请");
        }
        SysConsumableCategory category = categoryMapper.selectById(item.getConsumableCategoryId());
        if (category == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "耗材类别不存在");
        }
        if (category.getEnabled() == null || category.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "耗材类别已停用，不能申请该品目");
        }
        long quantity = request.quantity();
        if (quantity > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "申请数量超出上限");
        }

        SysUser applicant = userMapper.selectById(scope.userId());
        SysLab lab = labMapper.selectById(item.getLabId());
        String labName = lab == null ? null : lab.getName();
        String applicantName = applicant == null ? null : applicant.getDisplayName();

        ConsumableApply header = new ConsumableApply();
        header.setApplicantId(scope.userId());
        header.setLabId(item.getLabId());
        header.setApplicantNameSnapshot(applicantName);
        header.setLabNameSnapshot(labName);
        header.setPurpose(request.purpose().trim());
        header.setStatus("PENDING");
        header.setSubmittedAt(LocalDateTime.now(ZoneOffset.UTC));

        insertWithApplyNo(header);

        ConsumableApplyItem line = new ConsumableApplyItem();
        line.setConsumableApplyId(header.getId());
        line.setConsumableId(item.getId());
        line.setAppliedQuantity((int) quantity);
        line.setConsumableNameSnapshot(item.getName());
        line.setSpecificationSnapshot(item.getSpecification());
        line.setUnitSnapshot(item.getUnit());
        line.setCategoryNameSnapshot(category.getName());
        itemMapper.insert(line);

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", "PENDING");
        after.put("consumableId", String.valueOf(item.getId()));
        after.put("quantity", quantity);
        auditLog.record(scope, requestId, "CONSUMABLE_APPLY_SUBMITTED", "CONSUMABLE_APPLY",
                header.getId(), header.getApplyNo(), header.getLabId(),
                "提交耗材领用申请：" + item.getName() + " × " + quantity + " " + item.getUnit(),
                Map.of(), after);

        return toView(readMapper.find(header.getId()));
    }

    @Transactional
    public ConsumableApplyView review(AccessScope scope, String applyIdRaw, ReviewRequest request, String requestId) {
        if (!scope.isAssetAdmin() || scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有本实验室的资产管理员可以审核");
        }
        long applyId = BorrowService.parseId(applyIdRaw, "applyId");
        // 统一锁序（概设 §6「审核设备/耗材」）：锁启用实验室行 → 申请头
        ConsumableApply draft = headerMapper.selectById(applyId);
        if (draft == null || !scope.labId().equals(draft.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        labService.lockEnabledForNewBusiness(draft.getLabId());
        ConsumableApply header = headerMapper.selectByIdForUpdate(applyId);
        if (header == null || !scope.labId().equals(header.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        if (!"PENDING".equals(header.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请已审核，不能重复审核");
        }
        String decision = request.decision();
        String opinion = request.opinion().trim();

        AuditRecord record = new AuditRecord();
        record.setConsumableApplyId(applyId);
        record.setReviewerId(scope.userId());
        record.setDecision(decision);
        record.setReason(opinion);
        record.setReviewedAt(LocalDateTime.now(ZoneOffset.UTC));
        try {
            auditRecordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请已审核，不能重复审核");
        }

        headerMapper.updateStatus(applyId, decision);
        if ("APPROVED".equals(decision)) {
            List<ConsumableApplyItem> lines = itemMapper.selectByHeader(applyId);
            for (ConsumableApplyItem line : lines) {
                itemMapper.updateApprovedQuantity(line.getId(), line.getAppliedQuantity());
            }
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "PENDING");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", decision);
        after.put("opinion", opinion);
        auditLog.record(scope, requestId, "CONSUMABLE_APPLY_" + decision, "CONSUMABLE_APPLY",
                applyId, header.getApplyNo(), header.getLabId(),
                ("APPROVED".equals(decision) ? "通过" : "驳回") + "耗材领用申请：" + opinion,
                before, after);

        return toView(readMapper.find(applyId));
    }

    private void insertWithApplyNo(ConsumableApply header) {
        String prefix = "CA-" + LocalDate.now(ZoneOffset.UTC).toString().replace("-", "") + "-";
        for (int attempt = 0; attempt < MAX_APPLY_NO_RETRY; attempt++) {
            long next = headerMapper.countByPrefix(prefix) + 1 + attempt;
            header.setApplyNo(prefix + String.format("%04d", next));
            try {
                headerMapper.insert(header);
                return;
            } catch (DuplicateKeyException e) {
                header.setId(null);
            }
        }
        throw new BusinessException(ErrorCode.STATE_CONFLICT, "单号生成冲突，请稍后重试");
    }

    private boolean visible(AccessScope scope, ConsumableApplyRow row) {
        if (scope.isSystemAdmin()) {
            return true;
        }
        if (scope.isAssetAdmin()) {
            return scope.labId() != null && scope.labId().equals(row.labId);
        }
        return scope.userId() != null && scope.userId().equals(row.applicantId);
    }

    private ConsumableApplyView toView(ConsumableApplyRow row) {
        ConsumableSnapView consumable = new ConsumableSnapView(
                String.valueOf(row.itemConsumableId),
                row.itemCode,
                row.itemName,
                row.itemSpecification,
                row.itemUnit,
                row.itemCategoryId == null ? null : String.valueOf(row.itemCategoryId),
                row.itemCategoryName,
                String.valueOf(row.labId),
                row.labName);
        ConsumableApplyItemView line = new ConsumableApplyItemView(
                String.valueOf(row.itemId),
                consumable,
                row.appliedQuantity == null ? 0L : row.appliedQuantity.longValue(),
                row.approvedQuantity == null ? null : row.approvedQuantity.longValue());
        ConsumableAuditView audit = row.auditId == null ? null : new ConsumableAuditView(
                String.valueOf(row.auditId),
                row.auditDecision,
                row.auditOpinion,
                row.auditReviewerId == null ? null : new PersonView(String.valueOf(row.auditReviewerId), row.auditReviewerName),
                Times.utc(row.auditReviewedAt));
        return new ConsumableApplyView(
                String.valueOf(row.id),
                row.applyNo,
                String.valueOf(row.labId),
                row.labName,
                new PersonView(String.valueOf(row.applicantId), row.applicantName),
                row.purpose,
                row.status,
                row.executionStatus,
                row.progress,
                List.of(line),
                audit,
                Times.utc(row.submittedAt),
                Times.utc(row.issuedAt),
                row.issueOrderId == null ? null : String.valueOf(row.issueOrderId));
    }

    private long page(String raw) {
        if (raw == null || raw.isBlank()) {
            return 1;
        }
        try {
            long value = Long.parseLong(raw.trim());
            if (value < 1) {
                throw new NumberFormatException("non-positive");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须是正整数");
        }
    }

    private int size(String raw) {
        if (raw == null || raw.isBlank()) {
            return 20;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1) {
                throw new NumberFormatException("non-positive");
            }
            if (value > MAX_PAGE_SIZE) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 上限为 " + MAX_PAGE_SIZE);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须是正整数");
        }
    }

    private String enumeration(String raw, Set<String> allowed, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (!allowed.contains(value)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    field + " 只能是 " + String.join(" / ", allowed));
        }
        return value;
    }
}