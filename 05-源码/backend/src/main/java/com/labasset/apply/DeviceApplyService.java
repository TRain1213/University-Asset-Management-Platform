package com.labasset.apply;

import com.labasset.account.entity.Role;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.common.Instants;
import com.labasset.common.Times;
import com.labasset.device.DeviceAvailability;
import com.labasset.device.DeviceMapper;
import com.labasset.device.DeviceService;
import com.labasset.audit.AuditLog;
import com.labasset.document.entity.AssetBorrow;
import com.labasset.document.entity.AuditRecord;
import com.labasset.document.entity.DeviceApply;
import com.labasset.document.entity.DeviceApplyItem;
import com.labasset.lab.LabService;
import com.labasset.masterdata.entity.AssetDevice;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 设备申请（S21）：提交、列表、详情。
 *
 * <p>提交的锁序与 02-概要设计 §6 一致：**实验室行 → 设备行（deviceId 升序）→ 事实**。
 * 实验室行用 {@link LabService#lockEnabledForNewBusiness(long)}，与「停用实验室」抢同一把锁，
 * 所以停用不会插进一次提交的半中间。设备行按 ID 升序取，避免两台设备互锁时死锁。
 *
 * <p>提交**不预留设备**：审核通过不占，只有借出那一刻才占。所以这里只验「此刻可借」，
 * 不写任何借用记录；`executionStatus` 与 `progress` 全是读时投影。
 */
@Service
public class DeviceApplyService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_KEYWORD = 100;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int APPLY_NO_ATTEMPTS = 20;

    private static final Set<String> REVIEW_STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");
    private static final Set<String> EXECUTION_STATUSES = Set.of("NOT_LENT", "LENT");
    private static final Set<String> PROGRESSES = Set.of("WAIT_REVIEW", "REJECTED", "WAIT_LEND",
            "BORROWED", "PARTIALLY_RETURNED", "RETURNED");

    private final DeviceApplyReadMapper readMapper;
    private final com.labasset.document.mapper.DeviceApplyMapper headerMapper;
    private final com.labasset.document.mapper.DeviceApplyItemMapper itemMapper;
    private final LabService labService;
    private final DeviceService deviceService;
    private final DeviceMapper deviceMapper;
    private final com.labasset.document.mapper.AuditRecordMapper auditRecordMapper;
    private final AuditLog auditLog;
    private final com.labasset.document.mapper.AssetBorrowMapper borrowMapper;
    private final int maxApplyItems;

    public DeviceApplyService(DeviceApplyReadMapper readMapper,
                              com.labasset.document.mapper.DeviceApplyMapper headerMapper,
                              com.labasset.document.mapper.DeviceApplyItemMapper itemMapper,
                              LabService labService,
                              DeviceService deviceService,
                              DeviceMapper deviceMapper,
                              com.labasset.document.mapper.AuditRecordMapper auditRecordMapper,
                              AuditLog auditLog,
                              com.labasset.document.mapper.AssetBorrowMapper borrowMapper,
                              @Value("${labasset.limits.max-apply-items:50}") int maxApplyItems) {
        this.readMapper = readMapper;
        this.headerMapper = headerMapper;
        this.itemMapper = itemMapper;
        this.labService = labService;
        this.deviceService = deviceService;
        this.deviceMapper = deviceMapper;
        this.auditRecordMapper = auditRecordMapper;
        this.auditLog = auditLog;
        this.borrowMapper = borrowMapper;
        this.maxApplyItems = maxApplyItems;
    }

    // ---------------------------------------------------------------- 提交

    @Transactional
    public DeviceApplyView create(AccessScope scope, String applicantName, DeviceApplyCreateRequest request,
                                    String requestId) {
        if (scope.role() != Role.USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有使用人员可以提交设备申请");
        }
        List<Long> deviceIds = parseDeviceIds(request.deviceIds());
        if (deviceIds.size() > maxApplyItems) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "单次申请最多 " + maxApplyItems + " 台设备");
        }
        LocalDateTime expectedReturnAt = Instants.parseUtc(request.expectedReturnAt(), "expectedReturnAt");
        LocalDateTime submittedAt = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        if (!expectedReturnAt.isAfter(submittedAt)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "expectedReturnAt 必须晚于提交时刻");
        }

        // 先读快照：确认存在、同属一个实验室（细节校验都在拿锁之前做完，锁内只做重验）
        Long labId = null;
        String labName = null;
        Map<Long, DeviceSnapshotRow> snapshots = new LinkedHashMap<>();
        for (Long deviceId : deviceIds) {
            DeviceSnapshotRow snapshot = readMapper.selectSnapshot(deviceId);
            if (snapshot == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
            }
            if (labId == null) {
                labId = snapshot.getLabId();
                labName = snapshot.getLabName();
            } else if (!labId.equals(snapshot.getLabId())) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "一次申请只能选择同一实验室的设备");
            }
            snapshots.put(deviceId, snapshot);
        }

        // 锁序第一段：实验室行（停用实验室会在这里排队，或把我们挡回去）
        labService.lockEnabledForNewBusiness(labId);

        // 锁序第二段：设备行按 ID 升序，逐件重验「此刻可借」
        List<Long> ascending = new ArrayList<>(deviceIds);
        ascending.sort(Comparator.naturalOrder());
        for (Long deviceId : ascending) {
            AssetDevice device = deviceMapper.selectByIdForUpdate(deviceId);
            if (device == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
            }
            DeviceAvailability availability = deviceService.availability(deviceId);
            if (!availability.canBorrow()) {
                throw new BusinessException(ErrorCode.DEVICE_UNAVAILABLE,
                        "设备 " + device.getAssetNo() + " 当前不可借用，请刷新后重选");
            }
        }

        DeviceApply header = new DeviceApply();
        header.setApplyNo("PENDING");       // 占位，insertWithGeneratedNo 里换成当天序号
        header.setApplicantId(scope.userId());
        header.setLabId(labId);
        header.setApplicantNameSnapshot(applicantName);
        header.setLabNameSnapshot(labName);
        header.setPurpose(request.purpose().trim());
        header.setStatus("PENDING");
        header.setSubmittedAt(submittedAt);
        header.setExpectedReturnAt(expectedReturnAt);
        insertWithGeneratedNo(header, submittedAt);

        int line = 1;
        for (Long deviceId : deviceIds) {   // 明细按用户提交顺序落 line_no，快照取提交那一刻
            DeviceSnapshotRow snapshot = snapshots.get(deviceId);
            DeviceApplyItem item = new DeviceApplyItem();
            item.setDeviceApplyId(header.getId());
            item.setLineNo(line++);
            item.setAssetDeviceId(deviceId);
            item.setAssetNoSnapshot(snapshot.getAssetNo());
            item.setDeviceNameSnapshot(snapshot.getDeviceName());
            item.setModelNameSnapshot(snapshot.getModelName());
            item.setCategoryNameSnapshot(snapshot.getCategoryName());
            item.setSpecificationSnapshot(snapshot.getSpecification());
            itemMapper.insert(item);
        }
        // 提交也留痕：本人历史（P29）要能沿自己这条业务链看到「我什么时候提的单」
        auditLog.record(scope, requestId, "DEVICE_APPLY_SUBMITTED", "DEVICE_APPLY",
                header.getId(), header.getApplyNo(), header.getLabId(),
                "提交设备申请 " + header.getApplyNo() + "（" + deviceIds.size() + " 件）",
                null, java.util.Map.of("status", "PENDING", "itemCount", deviceIds.size()));
        return get(scope, header.getId());
    }

    /**
     * 单号 `DA-yyyyMMdd-NNNN`：当天序号。并发下两个人同时取到同一个号时后者撞 `uq_da_no`，
     * 捕获后重取——比「先查 max 再插」少一个窗口，也不依赖额外计数表。
     */
    private void insertWithGeneratedNo(DeviceApply header, LocalDateTime submittedAt) {
        String prefix = "DA-" + submittedAt.format(DAY) + "-";
        for (int attempt = 1; attempt <= APPLY_NO_ATTEMPTS; attempt++) {
            int used = readMapper.countByPrefix(prefix);
            String applyNo = prefix + String.format("%04d", used + 1);
            header.setApplyNo(applyNo);
            try {
                headerMapper.insert(header);
                return;
            } catch (DuplicateKeyException e) {
                // 号被抢了：下一轮重取；次数用尽还是要失败，不能静默丢单
            }
        }
        throw new BusinessException(ErrorCode.STATE_CONFLICT, "申请单号生成冲突，请重试");
    }

    private List<Long> parseDeviceIds(List<String> raw) {
        LinkedHashSet<Long> unique = new LinkedHashSet<>();
        for (String value : raw) {
            long id = parseId(value, "deviceIds");
            unique.add(id);
        }
        if (unique.size() != raw.size()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "同一申请内不能重复选择同一台设备");
        }
        return new ArrayList<>(unique);
    }

    // ---------------------------------------------------------------- 审核

    /**
     * 一级审核（S22）：持久状态 PENDING 才能转 APPROVED / REJECTED。
     *
     * <p>并发守卫靠锁源单行：两个管理员同时点通过/驳回，后者拿到锁时状态已经不是 PENDING，
     * 直接被 409 挡回——所以「只接受一次有效转换」不需要额外的版本号列。
     *
     * <p>审计事实与状态迁移在同一个事务里：先插 `audit_record`（`uq_audit_device` 一单一条兜底），
     * 再改 `device_apply.status`，最后补一条留痕。审核**不占设备**，`asset_borrow` 一行不动。
     */
    @Transactional
    public DeviceApplyView review(AccessScope scope, long applyId, ReviewRequest request, String requestId) {
        if (!scope.isAssetAdmin() || scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有本实验室的资产管理员可以审核");
        }
        // 统一锁序（概设 §6「审核设备/耗材」）：锁启用实验室行 → 申请头。
        // 锁前读只作定位；实验室停用时返回可识别冲突，不把停用实验室下的申请审成通过。
        DeviceApply draft = headerMapper.selectById(applyId);
        if (draft == null || !scope.labId().equals(draft.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        labService.lockEnabledForNewBusiness(draft.getLabId());
        DeviceApply header = headerMapper.selectByIdForUpdate(applyId);
        if (header == null || !scope.labId().equals(header.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        if (!"PENDING".equals(header.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请已审核，不能重复审核");
        }
        String decision = request.decision().trim();
        String opinion = request.opinion().trim();
        LocalDateTime reviewedAt = LocalDateTime.now(ZoneOffset.UTC).withNano(0);

        AuditRecord record = new AuditRecord();
        record.setDeviceApplyId(applyId);
        record.setReviewerId(scope.userId());
        record.setDecision(decision);
        record.setReason(opinion);
        record.setReviewedAt(reviewedAt);
        try {
            auditRecordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            // 理论上被行锁挡住不会走到这，但唯一键是最后一道兜底：宁可报冲突也不能写第二条结论
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请已审核，不能重复审核");
        }
        headerMapper.updateStatus(applyId, decision);

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "PENDING");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", decision);
        after.put("opinion", opinion);
        boolean approved = "APPROVED".equals(decision);
        auditLog.record(scope, requestId,
                approved ? "DEVICE_APPLY_APPROVED" : "DEVICE_APPLY_REJECTED", "DEVICE_APPLY", applyId,
                header.getApplyNo(), header.getLabId(),
                (approved ? "通过设备申请 " : "驳回设备申请 ") + header.getApplyNo(),
                before, after);
        return get(scope, applyId);
    }

    // ---------------------------------------------------------------- 借出

    /**
     * 整单借出（S25）：只有审核通过且尚未借出的单能办；一件成功就代表整单成功，任一件不满足整单不落。
     *
     * <p>锁序与 02-概要设计 §6 一致：幂等键（拦截器先占）→ 实验室行 → 申请头 → 设备 ID 升序 → 事实。
     * 实验室行与「停用实验室」抢同一把锁，停用不会插进一次借出的半中间；设备按 ID 升序取，避免互锁死锁。
     *
     * <p>预计归还时刻用**同一个借出时间**判：库里 `ck_borrow_due (due_at > borrowed_at)` 是最后一道，
     * 业务侧先在锁内判一次，逾期给 409 并提示另提申请，不让 3819 冒到界面上。
     *
     * <p>并发争同一台设备只成一次靠两道：设备行锁让第二个事务排队；`uq_borrow_active_device`
     * 兜住生成列 `active_generated` 的唯一性（REPEATABLE READ 下旧快照可能看不见刚提交的借用，
     * 唯一索引的插入检查看的是最新数据，所以第二笔插入会撞 1062）。
     */
    @Transactional
    public DeviceApplyView lend(AccessScope scope, long applyId, LendRequest request, String requestId) {
        if (!scope.isAssetAdmin() || scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有本实验室的资产管理员可以办理借出");
        }
        // 先无锁读一次只是为了知道该锁哪间实验室：实验室行必须排在申请头之前
        DeviceApply peek = headerMapper.selectById(applyId);
        if (peek == null || !scope.labId().equals(peek.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        labService.lockEnabledForNewBusiness(peek.getLabId());

        DeviceApply header = headerMapper.selectByIdForUpdate(applyId);
        if (header == null || !scope.labId().equals(header.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        if (!"APPROVED".equals(header.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT,
                    "PENDING".equals(header.getStatus()) ? "该申请尚未审核通过，不能借出" : "该申请已驳回，不能借出");
        }

        LocalDateTime borrowedAt = LocalDateTime.now(ZoneOffset.UTC).withNano(0);
        if (!header.getExpectedReturnAt().isAfter(borrowedAt)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT,
                    "该申请的预计归还时间已过（" + Times.utc(header.getExpectedReturnAt())
                            + "），不能借出，请让申请人重新提交申请");
        }

        List<DeviceApplyItem> items = new ArrayList<>(itemMapper.selectByHeader(applyId));
        if (items.isEmpty()) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请没有明细，不能借出");
        }
        items.sort(Comparator.comparing(DeviceApplyItem::getAssetDeviceId));

        List<Long> borrowIds = new ArrayList<>();
        for (DeviceApplyItem item : items) {
            if (borrowMapper.countByApplyItem(item.getId()) > 0) {
                throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请已借出，不能重复借出");
            }
            AssetDevice device = deviceMapper.selectByIdForUpdate(item.getAssetDeviceId());
            if (device == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
            }
            DeviceAvailability availability = deviceService.availability(item.getAssetDeviceId());
            if (!availability.canBorrow()) {
                throw new BusinessException(ErrorCode.DEVICE_UNAVAILABLE,
                        "设备 " + device.getAssetNo() + " 当前不可借用（有未结束借用或维修限制），整单未借出");
            }
            AssetBorrow borrow = new AssetBorrow();
            borrow.setDeviceApplyItemId(item.getId());
            borrow.setAssetDeviceId(item.getAssetDeviceId());
            borrow.setBorrowerId(header.getApplicantId());
            borrow.setBorrowedBy(scope.userId());     // 办理人取当前会话，不收客户端传的
            borrow.setBorrowedAt(borrowedAt);         // 整单同一时刻
            borrow.setDueAt(header.getExpectedReturnAt());
            borrow.setEndedAt(null);
            try {
                borrowMapper.insert(borrow);
            } catch (DuplicateKeyException e) {
                // uq_borrow_active_device：另一笔刚把同一台设备借走了
                throw new BusinessException(ErrorCode.DEVICE_UNAVAILABLE,
                        "设备 " + device.getAssetNo() + " 已被借出，请刷新后重试");
            }
            borrowIds.add(borrow.getId());
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "APPROVED");
        before.put("borrowedCount", 0);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", "APPROVED");
        after.put("borrowedCount", borrowIds.size());
        after.put("borrowedAt", Times.utc(borrowedAt));
        after.put("dueAt", Times.utc(header.getExpectedReturnAt()));
        auditLog.record(scope, requestId, "DEVICE_APPLY_LENT", "DEVICE_APPLY", applyId,
                header.getApplyNo(), header.getLabId(),
                "整单借出 " + header.getApplyNo() + "（" + borrowIds.size() + " 件）", before, after);
        return get(scope, applyId);
    }

    // ---------------------------------------------------------------- 查询

    public DeviceApplyPageView list(AccessScope scope, DeviceApplyQuery query, int page, int size) {
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Long scopeApplicantId = null;
        Long scopeLabId = null;
        if (scope.role() == Role.USER) {
            scopeApplicantId = scope.userId();
        } else if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
        }

        String keyword = blankToNull(query.q());
        if (keyword != null && keyword.length() > MAX_KEYWORD) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "q 最长 " + MAX_KEYWORD + " 个字符");
        }
        Long labId = query.labId() == null ? null : parseId(query.labId(), "labId");
        String reviewStatus = enumOrNull(query.reviewStatus(), REVIEW_STATUSES, "reviewStatus");
        String executionStatus = enumOrNull(query.executionStatus(), EXECUTION_STATUSES, "executionStatus");
        String progress = enumOrNull(query.progress(), PROGRESSES, "progress");

        long total = readMapper.count(scopeApplicantId, scopeLabId, keyword, labId,
                reviewStatus, executionStatus, progress);
        List<DeviceApplyRow> rows = readMapper.search(scopeApplicantId, scopeLabId, keyword, labId,
                reviewStatus, executionStatus, progress, (pageNo - 1) * pageSize, pageSize);
        if (rows.isEmpty()) {
            return DeviceApplyPageView.of(List.of(), pageNo, pageSize, total);
        }
        List<Long> ids = rows.stream().map(DeviceApplyRow::getId).toList();
        Map<Long, List<DeviceApplyItemRow>> itemsByApply = new LinkedHashMap<>();
        for (DeviceApplyItemRow item : readMapper.findItems(ids)) {
            itemsByApply.computeIfAbsent(item.getDeviceApplyId(), key -> new ArrayList<>()).add(item);
        }
        List<DeviceApplyView> views = new ArrayList<>(rows.size());
        for (DeviceApplyRow row : rows) {
            views.add(toView(row, itemsByApply.getOrDefault(row.getId(), List.of())));
        }
        return DeviceApplyPageView.of(views, pageNo, pageSize, total);
    }

    public DeviceApplyView get(AccessScope scope, long applyId) {
        DeviceApplyRow row = readMapper.find(applyId);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        requireVisible(scope, row);
        return toView(row, readMapper.findItems(List.of(applyId)));
    }

    private void requireVisible(AccessScope scope, DeviceApplyRow row) {
        if (scope.isSystemAdmin()) {
            return;
        }
        boolean visible = scope.role() == Role.USER
                ? scope.userId() != null && scope.userId().equals(row.getApplicantId())
                : scope.labId() != null && scope.labId().equals(row.getLabId());
        if (!visible) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
    }

    // ---------------------------------------------------------------- 投影

    private DeviceApplyView toView(DeviceApplyRow row, List<DeviceApplyItemRow> items) {
        List<DeviceApplyItemView> itemViews = new ArrayList<>(items.size());
        for (DeviceApplyItemRow item : items) {
            itemViews.add(toItemView(item));
        }
        AuditView audit = row.getAuditId() == null ? null : new AuditView(
                String.valueOf(row.getAuditId()),
                row.getAuditDecision(),
                row.getAuditOpinion(),
                new PersonView(String.valueOf(row.getReviewerId()), row.getReviewerName()),
                Times.utc(row.getReviewedAt()));
        return new DeviceApplyView(
                String.valueOf(row.getId()),
                row.getApplyNo(),
                String.valueOf(row.getLabId()),
                row.getLabNameSnapshot(),
                new PersonView(String.valueOf(row.getApplicantId()), row.getApplicantName()),
                row.getPurpose(),
                Times.utc(row.getExpectedReturnAt()),
                row.getStatus(),
                row.getExecutionStatus(),
                row.getProgress(),
                row.getItemCount() == null ? 0 : row.getItemCount(),
                row.getReturnedCount() == null ? 0 : row.getReturnedCount(),
                itemViews,
                audit,
                Times.utc(row.getSubmittedAt()),
                Times.utc(row.getLentAt()));
    }

    /**
     * 明细状态逐件派生（不落库）：没有借用 → 待借出；借用结束 → 已归还；
     * 有 PENDING 归还单 → 待确认归还；否则在外借。
     *
     * <p>审核未通过的申请，明细同样停在 WAIT_LEND——契约明确要求，别自作主张造一个「已驳回」态。
     */
    private DeviceApplyItemView toItemView(DeviceApplyItemRow item) {
        String status;
        if (item.getBorrowId() == null) {
            status = "WAIT_LEND";
        } else if (item.getBorrowEndedAt() != null) {
            status = "RETURNED";
        } else {
            status = item.getPendingReturnId() != null ? "RETURN_PENDING" : "BORROWED";
        }
        String returnId = item.getPendingReturnId() != null
                ? String.valueOf(item.getPendingReturnId())
                : (item.getLastReturnId() == null ? null : String.valueOf(item.getLastReturnId()));
        return new DeviceApplyItemView(
                String.valueOf(item.getId()),
                new DeviceSnapView(
                        String.valueOf(item.getAssetDeviceId()),
                        item.getAssetNoSnapshot(),
                        item.getDeviceNameSnapshot(),
                        String.valueOf(item.getDeviceLabId()),
                        item.getDeviceLabName(),
                        item.getCategoryId() == null ? null : String.valueOf(item.getCategoryId()),
                        item.getCategoryName(),
                        item.getModelNameSnapshot(),
                        item.getSpecificationSnapshot()),
                status,
                item.getBorrowId() == null ? null : String.valueOf(item.getBorrowId()),
                returnId);
    }

    // ---------------------------------------------------------------- 参数

    private static long parseId(String raw, String field) {
        return Ids.requireTrimmedPositiveId(raw, field);
    }

    private static String enumOrNull(String raw, Set<String> allowed, String field) {
        String value = blankToNull(raw);
        if (value == null) {
            return null;
        }
        if (!allowed.contains(value)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 取值不在允许范围内：" + value);
        }
        return value;
    }

    private static String blankToNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }
}
