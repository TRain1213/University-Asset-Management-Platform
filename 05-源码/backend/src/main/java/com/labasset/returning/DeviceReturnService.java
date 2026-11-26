package com.labasset.returning;

import com.labasset.account.entity.Role;
import com.labasset.apply.PersonView;
import com.labasset.audit.AuditLog;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.common.Times;
import com.labasset.document.entity.AssetBorrow;
import com.labasset.document.entity.DeviceApply;
import com.labasset.document.entity.DeviceApplyItem;
import com.labasset.document.entity.DeviceReturn;
import com.labasset.document.mapper.AssetBorrowMapper;
import com.labasset.document.mapper.DeviceApplyItemMapper;
import com.labasset.document.mapper.DeviceApplyMapper;
import com.labasset.document.mapper.DeviceReturnMapper;
import com.labasset.masterdata.mapper.AssetDeviceMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 归还登记（S26）：只登记、不释放设备。
 *
 * <p>锁序照 02-概要设计 §6：<b>申请头 → 设备 → 借用/归还事实</b>。
 * 归还属于「实验室停用仍可办理」的例外路径，因此这里不调用
 * {@code LabService.lockEnabledForNewBusiness}、也不判实验室是否启用。
 *
 * <p>登记后只有三件事发生：`device_return` 多一条 PENDING、设备展示态转为
 * RETURN_PENDING、留痕一条。借用仍有效（`ended_at` 为 NULL）、维修限制完全不动。
 */
@Service
public class DeviceReturnService {

    private static final int MAX_PAGE_SIZE = 100;

    private final DeviceReturnReadMapper readMapper;
    private final DeviceReturnMapper returnMapper;
    private final AssetBorrowMapper borrowMapper;
    private final DeviceApplyItemMapper itemMapper;
    private final DeviceApplyMapper applyMapper;
    private final AssetDeviceMapper deviceMapper;
    private final AuditLog auditLog;

    public DeviceReturnService(DeviceReturnReadMapper readMapper,
                               DeviceReturnMapper returnMapper,
                               AssetBorrowMapper borrowMapper,
                               DeviceApplyItemMapper itemMapper,
                               DeviceApplyMapper applyMapper,
                               AssetDeviceMapper deviceMapper,
                               AuditLog auditLog) {
        this.readMapper = readMapper;
        this.returnMapper = returnMapper;
        this.borrowMapper = borrowMapper;
        this.itemMapper = itemMapper;
        this.applyMapper = applyMapper;
        this.deviceMapper = deviceMapper;
        this.auditLog = auditLog;
    }

    @Transactional
    public DeviceReturnView create(AccessScope scope, DeviceReturnCreateRequest request, String requestId) {
        if (scope.role() != Role.USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有使用人员可以登记本人设备的归还");
        }
        long borrowId = parseId(request.borrowId(), "借用记录");

        // 先无锁读一次：不知道源申请与设备，就没法按「申请头 → 设备 → 事实」加锁。
        AssetBorrow peek = borrowMapper.selectById(borrowId);
        if (peek == null || peek.getBorrowerId() == null || !peek.getBorrowerId().equals(scope.userId())) {
            // 他人的借用一律按「不存在」处理：不泄露这台设备在谁手上。
            throw new BusinessException(ErrorCode.NOT_FOUND, "借用记录不存在");
        }
        DeviceApplyItem item = itemMapper.selectById(peek.getDeviceApplyItemId());
        if (item == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "借用记录不存在");
        }
        DeviceApply apply = applyMapper.selectByIdForUpdate(item.getDeviceApplyId());
        if (apply == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "借用记录不存在");
        }
        deviceMapper.selectByIdForUpdate(peek.getAssetDeviceId());

        AssetBorrow borrow = borrowMapper.selectByIdForUpdate(borrowId);
        if (borrow == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "借用记录不存在");
        }
        if (borrow.getEndedAt() != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该设备的借用已结束，不能重复登记归还");
        }
        if (returnMapper.selectByBorrowId(borrowId) != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该设备已登记归还，正在等待确认");
        }

        DeviceReturn row = new DeviceReturn();
        row.setBorrowId(borrowId);
        row.setReturnedBy(scope.userId());
        row.setSubmittedAt(LocalDateTime.now(ZoneOffset.UTC));
        row.setStatus("PENDING");
        row.setConditionNote(request.conditionNote());
        try {
            returnMapper.insert(row);
        } catch (DuplicateKeyException e) {
            // uq_return_borrow：一借用至多一条归还记录（并发登记由库兜底）
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该设备已登记归还，正在等待确认");
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "BORROWED");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", "PENDING");
        after.put("conditionNote", request.conditionNote());
        auditLog.record(scope, requestId, "DEVICE_RETURN_REGISTERED", "DEVICE_RETURN", row.getId(),
                apply.getApplyNo(), apply.getLabId(),
                "归还登记：" + apply.getApplyNo(), before, after);

        return get(scope, row.getId());
    }

    /**
     * 归还确认（S27）：只在这里真正释放设备。
     *
     * <p>锁序同登记：申请头 → 设备 → 归还/借用事实。停用实验室同样可以确认（历史收尾例外）。
     * 确认只做两件事：`device_return` 变 CONFIRMED、`asset_borrow.ended_at` 落时间。
     * <b>不动维修限制</b>——限制来自未闭合的报修单与 `restrict_flag`，不是来自借用。
     */
    @Transactional
    public DeviceReturnView confirm(AccessScope scope, long returnId, ConfirmActionRequest request, String requestId) {
        if (!scope.isAssetAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有资产管理员可以确认归还");
        }
        DeviceReturnRow peek = readMapper.find(returnId);
        if (peek == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
        }
        requireVisible(scope, peek);

        DeviceApply apply = applyMapper.selectByIdForUpdate(peek.getApplyId());
        if (apply == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
        }
        deviceMapper.selectByIdForUpdate(peek.getDeviceId());
        DeviceReturn ret = returnMapper.selectByIdForUpdate(returnId);
        if (ret == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
        }
        if (!"PENDING".equals(ret.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该归还已确认，不能重复确认");
        }
        AssetBorrow borrow = borrowMapper.selectByIdForUpdate(ret.getBorrowId());
        if (borrow == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
        }
        if (borrow.getEndedAt() != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该设备的借用已结束，不能重复确认");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (ret.getSubmittedAt() != null && now.isBefore(ret.getSubmittedAt())) {
            // ck_return_confirmation 要求 confirmed_at >= submitted_at
            now = ret.getSubmittedAt();
        }
        int updated = returnMapper.confirm(returnId, scope.userId(), now, request.remark());
        if (updated != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该归还已确认，不能重复确认");
        }
        int closed = borrowMapper.closeBorrow(borrow.getId(), now);
        if (closed != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该设备的借用已结束，不能重复确认");
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "PENDING");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", "CONFIRMED");
        after.put("confirmedAt", Times.utc(now));
        after.put("remark", request.remark());
        auditLog.record(scope, requestId, "DEVICE_RETURN_CONFIRMED", "DEVICE_RETURN", returnId,
                peek.getApplyNo(), peek.getLabId(),
                "归还确认：" + peek.getApplyNo(), before, after);

        return get(scope, returnId);
    }

    @Transactional(readOnly = true)
    public DeviceReturnView get(AccessScope scope, long id) {
        DeviceReturnRow row = readMapper.find(id);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
        }
        requireVisible(scope, row);
        return toView(row);
    }

    @Transactional(readOnly = true)
    public DeviceReturnPageView list(AccessScope scope, DeviceReturnQuery query, int page, int size) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须从 1 开始");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须在 1—" + MAX_PAGE_SIZE + " 之间");
        }
        String status = query.status();
        if (status != null && !"PENDING".equals(status) && !"CONFIRMED".equals(status)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只能是 PENDING 或 CONFIRMED");
        }
        String q = query.q() == null || query.q().isBlank() ? null : query.q().trim();
        if (q != null && q.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "q 最长 100 字");
        }
        Long scopeApplicantId = null;
        Long scopeLabId = null;
        if (!scope.isSystemAdmin()) {
            if (scope.isAssetAdmin()) {
                if (scope.labId() == null) {
                    throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
                }
                scopeLabId = scope.labId();
            } else {
                scopeApplicantId = scope.userId();
            }
        }
        long offset = (long) (page - 1) * size;
        long total = readMapper.countSearch(q, query.labId(), status, scopeApplicantId, scopeLabId);
        List<DeviceReturnRow> rows = total == 0
                ? List.of()
                : readMapper.search(q, query.labId(), status, scopeApplicantId, scopeLabId, offset, size);
        List<DeviceReturnView> items = new ArrayList<>(rows.size());
        for (DeviceReturnRow row : rows) {
            items.add(toView(row));
        }
        return DeviceReturnPageView.of(items, page, size, total);
    }

    private void requireVisible(AccessScope scope, DeviceReturnRow row) {
        if (scope.isSystemAdmin()) {
            return;
        }
        if (scope.isAssetAdmin()) {
            if (scope.labId() == null || !scope.labId().equals(row.getLabId())) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
            }
            return;
        }
        if (!scope.userId().equals(row.getApplicantId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
        }
    }

    private DeviceReturnView toView(DeviceReturnRow row) {
        PersonView registrant = row.getRegistrantId() == null
                ? null
                : new PersonView(String.valueOf(row.getRegistrantId()), row.getRegistrantName());
        PersonView confirmer = row.getConfirmerId() == null
                ? null
                : new PersonView(String.valueOf(row.getConfirmerId()), row.getConfirmerName());
        return new DeviceReturnView(
                String.valueOf(row.getId()),
                String.valueOf(row.getBorrowId()),
                String.valueOf(row.getDeviceId()),
                String.valueOf(row.getLabId()),
                row.getApplyId() == null ? null : String.valueOf(row.getApplyId()),
                row.getApplyNo(),
                row.getAssetNo(),
                row.getDeviceName(),
                registrant,
                row.getConditionNote(),
                row.getStatus(),
                row.getSubmittedAt() == null ? null : Times.utc(row.getSubmittedAt()),
                confirmer,
                row.getConfirmedAt() == null ? null : Times.utc(row.getConfirmedAt()));
    }

    private static long parseId(String raw, String field) {
        return Ids.requireDigitIdNoTrim(raw, field);
    }
}
