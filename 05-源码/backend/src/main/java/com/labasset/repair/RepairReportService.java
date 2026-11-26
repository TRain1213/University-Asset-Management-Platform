package com.labasset.repair;

import com.labasset.account.entity.SysLab;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.apply.PersonView;
import com.labasset.audit.AuditLog;
import com.labasset.auth.AccessScope;
import com.labasset.lab.LabService;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.common.Times;
import com.labasset.document.entity.AssetBorrow;
import com.labasset.document.entity.DeviceRepairRecord;
import com.labasset.document.entity.DeviceRepairReport;
import com.labasset.document.entity.DeviceReturn;
import com.labasset.document.mapper.AssetBorrowMapper;
import com.labasset.document.mapper.DeviceRepairRecordMapper;
import com.labasset.document.mapper.DeviceRepairReportMapper;
import com.labasset.document.mapper.DeviceReturnMapper;
import com.labasset.masterdata.entity.AssetDevice;
import com.labasset.masterdata.mapper.AssetDeviceMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 报修登记（S29，API-061/062/063）。
 *
 * <p>两件事同时成立才算登记成功：**报修单落库** + **设备置 restrict_flag=1**（报修即限制）。
 * 已借出的设备不解除借用关系——限制和借用是两条独立事实，S30 的维修结果只解限制、不碰借用。
 */
@Service
public class RepairReportService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final RepairReportReadMapper readMapper;
    private final RepairRecordReadMapper recordReadMapper;
    private final DeviceRepairReportMapper reportMapper;
    private final DeviceRepairRecordMapper recordMapper;
    private final DeviceReturnMapper returnMapper;
    private final AssetBorrowMapper borrowMapper;
    private final AssetDeviceMapper deviceMapper;
    private final SysLabMapper labMapper;
    private final LabService labService;
    private final AuditLog auditLog;

    public RepairReportService(RepairReportReadMapper readMapper,
                               RepairRecordReadMapper recordReadMapper,
                               DeviceRepairReportMapper reportMapper,
                               DeviceRepairRecordMapper recordMapper,
                               DeviceReturnMapper returnMapper,
                               AssetBorrowMapper borrowMapper,
                               AssetDeviceMapper deviceMapper,
                               SysLabMapper labMapper,
                               LabService labService,
                               AuditLog auditLog) {
        this.readMapper = readMapper;
        this.recordReadMapper = recordReadMapper;
        this.reportMapper = reportMapper;
        this.recordMapper = recordMapper;
        this.returnMapper = returnMapper;
        this.borrowMapper = borrowMapper;
        this.deviceMapper = deviceMapper;
        this.labMapper = labMapper;
        this.labService = labService;
        this.auditLog = auditLog;
    }

    public RepairReportPageView list(AccessScope scope, RepairReportQuery query, int page, int size) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须从 1 开始");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须在 1—" + MAX_PAGE_SIZE + " 之间");
        }
        String status = blankToNull(query.status());
        if (status != null && !"REPORTED".equals(status) && !"PROCESSING".equals(status)
                && !"COMPLETED".equals(status)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只能是 REPORTED、PROCESSING 或 COMPLETED");
        }
        String q = blankToNull(query.q());
        if (q != null && q.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "q 最长 100 字");
        }
        Long labId = optionalId(query.labId(), "labId");
        Long deviceId = optionalId(query.deviceId(), "deviceId");
        boolean openOnly = parseUnfinished(query.unfinished());
        if (openOnly && status != null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "unfinished 与 status 不能同时使用：要按状态筛就传 status，要排除已完结就传 unfinished=true");
        }

        Long scopeReporterId = null;
        Long scopeLabId = null;
        if (!scope.isSystemAdmin()) {
            if (scope.isAssetAdmin()) {
                if (scope.labId() == null) {
                    throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
                }
                scopeLabId = scope.labId();
            } else {
                scopeReporterId = scope.userId();
            }
        }

        long offset = (long) (page - 1) * size;
        long total = readMapper.countSearch(q, labId, deviceId, status, openOnly, scopeReporterId, scopeLabId);
        List<RepairReportRow> rows = total == 0
                ? List.of()
                : readMapper.search(q, labId, deviceId, status, openOnly, scopeReporterId, scopeLabId, offset, size);
        List<RepairReportView> items = new ArrayList<>(rows.size());
        for (RepairReportRow row : rows) {
            items.add(toView(row));
        }
        return RepairReportPageView.of(items, page, size, total);
    }

    public RepairReportView get(AccessScope scope, long reportId) {
        RepairReportRow row = readMapper.find(reportId);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "报修单不存在");
        }
        if (!scope.isSystemAdmin()) {
            if (scope.isAssetAdmin()) {
                if (scope.labId() == null || !scope.labId().equals(row.getLabId())) {
                    throw new BusinessException(ErrorCode.NOT_FOUND, "报修单不存在");
                }
            } else if (!scope.userId().equals(row.getReporterId())) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "报修单不存在");
            }
        }
        return toView(row);
    }

    @Transactional
    public RepairReportView create(AccessScope scope, RepairReportCreateRequest body, String requestId) {
        if (scope.isAssetAdmin() || scope.isSystemAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "报修由使用人员提交");
        }
        long deviceId = requiredId(body.deviceId(), "设备");
        String fault = body.faultDescription().trim();
        if (fault.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "故障描述不能为空");
        }

        // 统一锁序（概要设计 §6「报修提交」）：先锁启用实验室行，再锁设备行。
        // 先用普通读定位 labId，锁前读只作定位；锁到实验室行之后再用当前读重验设备。
        AssetDevice head = deviceMapper.selectById(deviceId);
        if (head == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        SysLab held;
        try {
            held = labService.lockEnabledForNewBusiness(head.getLabId());
        } catch (BusinessException blocked) {
            // 对使用人员一律按「设备不存在」处理，不暴露实验室已停用
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        AssetDevice device = deviceMapper.selectByIdForUpdate(deviceId);
        if (device == null || !head.getLabId().equals(device.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        SysLab lab = held;

        AssetBorrow active = borrowMapper.selectActiveByDevice(deviceId);
        if (active != null && !scope.userId().equals(active.getBorrowerId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }

        if (reportMapper.countOpenByDevice(deviceId) > 0) {
            throw new BusinessException(ErrorCode.OPEN_REPORT_EXISTS, "该设备已有未关闭的报修单");
        }
        if (device.getRestrictFlag() != null && device.getRestrictFlag() == 1) {
            throw new BusinessException(ErrorCode.UNREPAIRED_LOCKED, "该设备此前维修未修复，本期不可再次报修");
        }

        Long sourceReturnId = null;
        if (body.sourceReturnId() != null && !body.sourceReturnId().isBlank()) {
            long returnId = requiredId(body.sourceReturnId(), "归还记录");
            DeviceReturn back = returnMapper.selectById(returnId);
            if (back == null || back.getReturnedBy() == null || !back.getReturnedBy().equals(scope.userId())) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "归还记录不存在");
            }
            AssetBorrow source = borrowMapper.selectById(back.getBorrowId());
            if (source == null || !deviceIdEquals(source.getAssetDeviceId(), deviceId)) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "归还记录与设备不匹配");
            }
            sourceReturnId = returnId;
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        DeviceRepairReport row = new DeviceRepairReport();
        row.setReportNo(nextReportNo(now));
        row.setAssetDeviceId(deviceId);
        row.setLabId(device.getLabId());
        row.setReporterId(scope.userId());
        row.setSourceReturnId(sourceReturnId);
        row.setDeviceNameSnapshot(device.getName());
        row.setLabNameSnapshot(lab.getName());
        row.setFaultDescription(fault);
        row.setReportedAt(now);
        row.setStatus("REPORTED");
        row.setClosedAt(null);

        int inserted;
        try {
            inserted = reportMapper.insert(row);
        } catch (DuplicateKeyException e) {
            // 同设备并发报修：uq_report_open_device 兜唯一性
            throw new BusinessException(ErrorCode.OPEN_REPORT_EXISTS, "该设备已有未关闭的报修单");
        }
        if (inserted != 1 || row.getId() == null) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "报修单写入失败");
        }

        deviceMapper.updateRestrictFlag(deviceId, 1);

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", null);
        before.put("restrictFlag", device.getRestrictFlag());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", "REPORTED");
        after.put("restrictFlag", 1);
        auditLog.record(scope, requestId, "REPAIR_REPORTED", "REPAIR_REPORT", row.getId(),
                row.getReportNo(), device.getLabId(),
                "登记设备报修 " + row.getReportNo() + "（" + device.getAssetNo() + "）",
                before, after);

        return get(scope, row.getId());
    }

    // ------------------------------------------------------------ S30 处理与结果

    @Transactional
    public RepairReportView startProcessing(AccessScope scope, long reportId,
                                            RepairProgressRequest body, String requestId) {
        requireAssetAdminOfLab(scope);
        DeviceRepairReport row = reportMapper.selectByIdForUpdate(reportId);
        if (row == null || !row.getLabId().equals(scope.labId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "报修单不存在");
        }
        if (!"REPORTED".equals(row.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该报修单已开始处理或已完结");
        }
        String remark = body.remark().trim();
        if (reportMapper.updateStatus(reportId, "REPORTED", "PROCESSING") != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该报修单已开始处理或已完结");
        }
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "REPORTED");
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", "PROCESSING");
        after.put("remark", remark);
        auditLog.record(scope, requestId, "REPAIR_PROCESSING_STARTED", "REPAIR_REPORT", reportId,
                row.getReportNo(), row.getLabId(), "开始处理报修 " + row.getReportNo(), before, after);
        return get(scope, reportId);
    }

    @Transactional
    public RepairReportView recordResult(AccessScope scope, long reportId,
                                         RepairFinalRequest body, String requestId) {
        requireAssetAdminOfLab(scope);
        DeviceRepairReport preview = reportMapper.selectById(reportId);
        if (preview == null || !preview.getLabId().equals(scope.labId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "报修单不存在");
        }
        AssetDevice device = deviceMapper.selectByIdForUpdate(preview.getAssetDeviceId());
        if (device == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "报修单不存在");
        }
        DeviceRepairReport row = reportMapper.selectByIdForUpdate(reportId);
        if (row == null || !row.getLabId().equals(scope.labId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "报修单不存在");
        }
        if (!"PROCESSING".equals(row.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "报修单还没开始处理，不能登记结果");
        }
        if (recordReadMapper.findByReport(reportId) != null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该报修单已登记最终结果");
        }

        BigDecimal cost;
        try {
            cost = new BigDecimal(body.cost());
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "费用必须是非负的两位小数，例如 0.00");
        }
        if (cost.signum() < 0 || cost.precision() > 12) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "费用必须是非负的两位小数，例如 0.00");
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        DeviceRepairRecord record = new DeviceRepairRecord();
        record.setRepairReportId(reportId);
        record.setRepairerName(body.repairerName().trim());
        record.setHandledBy(scope.userId());
        record.setResult(body.result());
        record.setProcessNote(body.resultDescription().trim());
        record.setCost(cost);
        record.setFinishedAt(now);
        int inserted;
        try {
            inserted = recordMapper.insert(record);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该报修单已登记最终结果");
        }
        if (inserted != 1) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR, "维修记录写入失败");
        }

        if (reportMapper.complete(reportId, now) != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "报修单状态已变化，请刷新后重试");
        }
        if ("REPAIRED".equals(body.result())) {
            deviceMapper.updateRestrictFlag(row.getAssetDeviceId(), 0);
        }

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("status", "PROCESSING");
        before.put("restrictFlag", device.getRestrictFlag());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", "COMPLETED");
        after.put("result", body.result());
        after.put("cost", body.cost());
        after.put("restrictFlag", "REPAIRED".equals(body.result()) ? 0 : 1);
        auditLog.record(scope, requestId, "REPAIR_COMPLETED", "REPAIR_REPORT", reportId,
                row.getReportNo(), row.getLabId(),
                ("REPAIRED".equals(body.result()) ? "维修完成（已修复）" : "维修完成（未修复，保持限制）")
                        + " " + row.getReportNo(),
                before, after);
        return get(scope, reportId);
    }

    public RepairRecordPageView listRecords(AccessScope scope, RepairRecordQuery query, int page, int size) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须从 1 开始");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须在 1—" + MAX_PAGE_SIZE + " 之间");
        }
        String result = blankToNull(query.result());
        if (result != null && !"REPAIRED".equals(result) && !"UNREPAIRED".equals(result)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "result 只能是 REPAIRED 或 UNREPAIRED");
        }
        String q = blankToNull(query.q());
        if (q != null && q.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "q 最长 100 字");
        }
        Long labId = optionalId(query.labId(), "labId");
        Long deviceId = optionalId(query.deviceId(), "deviceId");

        Long scopeReporterId = null;
        Long scopeLabId = null;
        if (!scope.isSystemAdmin()) {
            if (scope.isAssetAdmin()) {
                if (scope.labId() == null) {
                    throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
                }
                scopeLabId = scope.labId();
            } else {
                scopeReporterId = scope.userId();
            }
        }

        long offset = (long) (page - 1) * size;
        long total = recordReadMapper.countSearch(q, labId, deviceId, result, scopeReporterId, scopeLabId);
        List<RepairRecordRow> rows = total == 0
                ? List.of()
                : recordReadMapper.search(q, labId, deviceId, result, scopeReporterId, scopeLabId, offset, size);
        List<RepairRecordView> items = new ArrayList<>(rows.size());
        for (RepairRecordRow row : rows) {
            items.add(toRecordView(row));
        }
        return RepairRecordPageView.of(items, page, size, total);
    }

    public RepairRecordView getRecord(AccessScope scope, long recordId) {
        RepairRecordRow row = recordReadMapper.find(recordId);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "维修记录不存在");
        }
        if (!scope.isSystemAdmin()) {
            if (scope.isAssetAdmin()) {
                if (scope.labId() == null || !scope.labId().equals(row.getLabId())) {
                    throw new BusinessException(ErrorCode.NOT_FOUND, "维修记录不存在");
                }
            } else if (!scope.userId().equals(row.getReporterId())) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "维修记录不存在");
            }
        }
        return toRecordView(row);
    }

    private void requireAssetAdminOfLab(AccessScope scope) {
        if (!scope.isAssetAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有资产管理员能处理报修");
        }
        if (scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
        }
    }

    private RepairRecordView toRecordView(RepairRecordRow row) {
        PersonView recorder = row.getRecorderId() == null
                ? null
                : new PersonView(String.valueOf(row.getRecorderId()), row.getRecorderName());
        String restrictionAfter = "REPAIRED".equals(row.getResult()) ? "RELEASED" : "RESTRICTED";
        return new RepairRecordView(
                String.valueOf(row.getId()),
                String.valueOf(row.getReportId()),
                row.getReportNo(),
                String.valueOf(row.getDeviceId()),
                row.getAssetNo(),
                row.getDeviceName(),
                String.valueOf(row.getLabId()),
                row.getFaultDescription(),
                row.getRepairerName(),
                row.getResult(),
                row.getResultDescription(),
                row.getCost(),
                restrictionAfter,
                recorder,
                row.getFinishedAt() == null ? null : Times.utc(row.getFinishedAt()));
    }

    // ------------------------------------------------------------ 内部

    private String nextReportNo(LocalDateTime now) {
        String prefix = "RN-" + DAY.format(now) + "-";
        int base = readMapper.countByPrefix(prefix) + 1;
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = prefix + String.format("%04d", base + attempt);
            if (readMapper.countByPrefix(candidate) == 0) {
                return candidate;
            }
        }
        throw new BusinessException(ErrorCode.STATE_CONFLICT, "当日报修单号已用尽，请稍后重试");
    }

    private RepairReportView toView(RepairReportRow row) {
        ReportedDeviceSnapView device = new ReportedDeviceSnapView(
                String.valueOf(row.getDeviceId()),
                row.getDeviceName(),
                String.valueOf(row.getLabId()),
                row.getLabName());
        PersonView reporter = row.getReporterId() == null
                ? null
                : new PersonView(String.valueOf(row.getReporterId()), row.getReporterName());
        RepairRecordView record = row.getFinalRecordId() == null
                ? null
                : new RepairRecordView(
                        String.valueOf(row.getFinalRecordId()),
                        String.valueOf(row.getId()),
                        row.getReportNo(),
                        String.valueOf(row.getDeviceId()),
                        row.getAssetNo(),
                        row.getDeviceName(),
                        String.valueOf(row.getLabId()),
                        row.getFaultDescription(),
                        row.getRepairerName(),
                        row.getResult(),
                        row.getResultDescription(),
                        row.getCost(),
                        "REPAIRED".equals(row.getResult()) ? "RELEASED" : "RESTRICTED",
                        row.getRecordHandlerId() == null
                                ? null
                                : new PersonView(String.valueOf(row.getRecordHandlerId()), row.getRecordHandlerName()),
                        row.getFinishedAt() == null ? null : Times.utc(row.getFinishedAt()));
        return new RepairReportView(
                String.valueOf(row.getId()),
                row.getReportNo(),
                String.valueOf(row.getLabId()),
                device,
                reporter,
                row.getSourceReturnId() == null ? null : String.valueOf(row.getSourceReturnId()),
                row.getFaultDescription(),
                row.getStatus(),
                row.getProcessRemark(),
                row.getReportedAt() == null ? null : Times.utc(row.getReportedAt()),
                row.getProcessingAt() == null ? null : Times.utc(row.getProcessingAt()),
                row.getCompletedAt() == null ? null : Times.utc(row.getCompletedAt()),
                record);
    }

    private static boolean deviceIdEquals(Long a, long b) {
        return a != null && a == b;
    }

    public static long parseId(String raw, String field) {
        return requiredId(raw, field);
    }

    private static long requiredId(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " ID 不能为空");
        }
        return Ids.requireDigitId(raw, field);
    }

    private static Long optionalId(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return requiredId(raw, field);
    }

    /**
     * 「只看未完结」（R3-01）：交给数据库排除 COMPLETED，避免前端只过滤当前页、后续页漏行。
     * 只接受 true/false/1/0/空；空与 false 等价。
     */
    private static boolean parseUnfinished(String raw) {
        String value = blankToNull(raw);
        if (value == null) {
            return false;
        }
        String lower = value.toLowerCase(java.util.Locale.ROOT);
        if ("true".equals(lower) || "1".equals(lower)) {
            return true;
        }
        if ("false".equals(lower) || "0".equals(lower)) {
            return false;
        }
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "unfinished 只能是 true 或 false");
    }

    private static String blankToNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }
}