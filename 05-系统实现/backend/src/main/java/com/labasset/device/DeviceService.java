package com.labasset.device;

import com.labasset.account.entity.Role;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import static com.labasset.common.Strings.blankToNull;
import com.labasset.lab.LabService;
import com.labasset.masterdata.entity.AssetDevice;
import com.labasset.masterdata.entity.LedgerEntry;
import com.labasset.masterdata.entity.SysDeviceCategory;
import com.labasset.masterdata.entity.SysDeviceModel;
import com.labasset.masterdata.mapper.AssetDeviceMapper;
import com.labasset.masterdata.mapper.LedgerEntryMapper;
import com.labasset.masterdata.mapper.SysDeviceCategoryMapper;
import com.labasset.masterdata.mapper.SysDeviceModelMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;

/**
 * 单件设备登记、编辑、查询（S18）。
 *
 * <p>三条规矩：
 * <ol>
 *   <li><b>归属不给改</b>：实验室来自当前资产管理员的账号，资产编号创建后不可改，请求里也没有这些键。</li>
 *   <li><b>状态不给写</b>：借用与维修状态全部由事实推导，本类只写主数据；{@code restrict_flag} 属报修流程，不在这里碰。</li>
 *   <li><b>登记即建台账</b>：新建在同一个事务里写 {@code asset_device} 与它唯一的 {@code ledger_entry}，事务外看不到只有一半的状态。</li>
 * </ol>
 */
@Service
public class DeviceService {

    private static final int MAX_SIZE = 100;

    private final DeviceMapper deviceMapper;
    private final AssetDeviceMapper assetDeviceMapper;
    private final LedgerEntryMapper ledgerEntryMapper;
    private final SysDeviceModelMapper modelMapper;
    private final SysDeviceCategoryMapper categoryMapper;
    private final LabService labService;

    public DeviceService(DeviceMapper deviceMapper,
                         AssetDeviceMapper assetDeviceMapper,
                         LedgerEntryMapper ledgerEntryMapper,
                         SysDeviceModelMapper modelMapper,
                         SysDeviceCategoryMapper categoryMapper,
                         LabService labService) {
        this.deviceMapper = deviceMapper;
        this.assetDeviceMapper = assetDeviceMapper;
        this.ledgerEntryMapper = ledgerEntryMapper;
        this.modelMapper = modelMapper;
        this.categoryMapper = categoryMapper;
        this.labService = labService;
    }

    @Transactional(readOnly = true)
    public DevicePageView list(AccessScope scope, DeviceQuery query, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), MAX_SIZE);

        boolean userVisibleOnly = scope.role() == Role.USER;
        Long scopeLabId = null;

        String keyword = blankToNull(query.q());
        Long labId = parseId(query.labId(), "labId");
        Long categoryId = parseId(query.deviceCategoryId(), "deviceCategoryId");
        Long modelId = parseId(query.deviceModelId(), "deviceModelId");
        String location = blankToNull(query.storageLocation());
        String displayStatus = DeviceDisplayStatus.parse(query.displayStatus());

        long total = deviceMapper.count(keyword, labId, categoryId, modelId, location, displayStatus,
                query.canBorrow(), scopeLabId, userVisibleOnly);
        List<DeviceRow> rows = deviceMapper.search(keyword, labId, categoryId, modelId, location, displayStatus,
                query.canBorrow(), scopeLabId, userVisibleOnly, (p - 1) * s, s);
        List<DeviceView> items = rows.stream().map(DeviceView::of).toList();
        return DevicePageView.of(items, p, s, total);
    }

    @Transactional(readOnly = true)
    public DeviceView get(AccessScope scope, long deviceId) {
        boolean userVisibleOnly = scope.role() == Role.USER;
        Long scopeLabId = null;
        DeviceRow row = deviceMapper.findVisible(deviceId, scopeLabId, userVisibleOnly);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        return DeviceView.of(row);
    }

    @Transactional
    public DeviceView create(AccessScope scope, DeviceCreateRequest body) {
        long labId = requireOwnLab(scope);
        // 先锁实验室行再看启用：与实验室停用抢同一把锁，不会出现「刚停用又登进来一批设备」。
        labService.lockEnabledForNewBusiness(labId);
        SysDeviceModel model = requireUsableModel(parseRequiredId(body.deviceModelId(), "deviceModelId"));

        String assetNo = body.assetNo().trim();
        if (assetDeviceMapper.countByAssetNo(assetNo) > 0) {
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "资产编号已存在");
        }

        AssetDevice device = new AssetDevice();
        device.setAssetNo(assetNo);
        device.setName(body.name().trim());
        device.setLabId(labId);
        device.setDeviceModelId(model.getId());
        device.setSerialNo(blankToNull(body.serialNo()));
        device.setLocation(blankToNull(body.storageLocation()));
        device.setRestrictFlag(0);
        device.setAcquiredAt(parseInstant(body.acquiredAt(), "acquiredAt"));
        device.setRemark(blankToNull(body.remark()));
        device.setCreatedBy(scope.userId());
        try {
            assetDeviceMapper.insert(device);
        } catch (DuplicateKeyException e) {
            // 前面查过一次，这里是并发下的兜底：唯一键 uq_device_asset_no 说了算。
            throw new BusinessException(ErrorCode.DUPLICATE_IDENTIFIER, "资产编号已存在");
        }

        LedgerEntry ledger = new LedgerEntry();
        ledger.setAssetDeviceId(device.getId());
        ledger.setMaintainedBy(scope.userId());
        ledger.setMaintainedAt(LocalDateTime.now(ZoneOffset.UTC));
        ledger.setRemark("设备登记自动建账");
        ledgerEntryMapper.insert(ledger);

        return get(scope, device.getId());
    }

    @Transactional
    public DeviceView update(AccessScope scope, long deviceId, DeviceUpdateRequest body) {
        if (!scope.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有管理员能维护设备资料");
        }
        AssetDevice current = deviceMapper.selectByIdForUpdate(deviceId);
        if (current == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }

        long modelId = parseRequiredId(body.deviceModelId(), "deviceModelId");
        if (!Objects.equals(modelId, current.getDeviceModelId())) {
            // 契约：已有任何申请/借还/报修关联就冻结型号与派生类别；只改名称位置不受限。
            if (deviceMapper.countBusinessHistory(deviceId) > 0) {
                throw new BusinessException(ErrorCode.IMMUTABLE_HISTORY, "设备已有业务记录，不能更换型号");
            }
            requireUsableModel(modelId);
        }

        deviceMapper.updateFields(deviceId,
                body.name().trim(),
                modelId,
                blankToNull(body.storageLocation()),
                blankToNull(body.remark()),
                parseInstant(body.acquiredAt(), "acquiredAt"),
                blankToNull(body.serialNo()));
        return get(scope, deviceId);
    }

    @Transactional
    public void delete(AccessScope scope, long deviceId) {
        if (!scope.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有管理员能维护设备资料");
        }
        AssetDevice current = deviceMapper.selectByIdForUpdate(deviceId);
        if (current == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        if (deviceMapper.countActiveBorrows(deviceId) > 0) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "设备在借，不能删除");
        }
        Integer restrict = deviceMapper.selectRestrictFlag(deviceId);
        if (deviceMapper.countOpenReports(deviceId) > 0 || (restrict != null && restrict == 1)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "设备有未闭合报修，不能删除");
        }
        if (deviceMapper.countBusinessHistory(deviceId) > 0) {
            throw new BusinessException(ErrorCode.REFERENCE_EXISTS, "设备已有业务记录，不能删除");
        }
        // 台账是登记时自动建的从属行，跟设备一起走；业务历史在上面已经拦掉了，所以这里不会丢证据。
        ledgerEntryMapper.deleteByAssetDeviceId(deviceId);
        deviceMapper.deleteById(deviceId);
    }

    /**
     * 单台设备的原始事实与判定（S20）。查询与派生分开：查询只认表，判定只认 {@link DeviceAvailability}。
     * 不对外暴露 HTTP —— S21 起在申请与借出前用 {@link #requireBorrowable(long)} 把守。
     */
    @Transactional(readOnly = true)
    public DeviceAvailability availability(long deviceId) {
        DeviceFacts facts = deviceMapper.selectFacts(deviceId);
        if (facts == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        return DeviceAvailability.of(facts);
    }

    /**
     * 事务锁内当前读（规避 REPEATABLE READ 旧快照导致并发报修与借出竞争）：
     * 在已持有设备/实验室行锁后调用，对借用与报修事实表做 FOR SHARE 当前读。
     */
    public DeviceAvailability availabilityCurrentRead(long deviceId) {
        DeviceFacts flags = deviceMapper.selectFlagsCurrent(deviceId);
        if (flags == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        DeviceFacts current = new DeviceFacts();
        current.setActiveBorrows(deviceMapper.countActiveBorrowsCurrent(deviceId));
        current.setPendingReturns(0);
        current.setOpenReports(deviceMapper.countOpenReportsCurrent(deviceId));
        current.setRestrictFlag(flags.getRestrictFlag());
        current.setLabEnabled(flags.getLabEnabled());
        current.setModelEnabled(flags.getModelEnabled());
        current.setCategoryEnabled(flags.getCategoryEnabled());
        return DeviceAvailability.of(current);
    }

    /** 借出前的前置判定：不可借一律 409，提示里不透露具体是哪一项不满足。 */
    public void requireBorrowable(long deviceId, String who) {
        DeviceAvailability availability = availability(deviceId);
        if (!availability.canBorrow()) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, who + "当前不可借用");
        }
    }

    private long requireOwnLab(AccessScope scope) {
        if (!scope.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有管理员能维护设备资料");
        }
        if (scope.labId() != null) {
            return scope.labId();
        }
        return labService.options(scope, null, 1, 1).items().stream()
                .findFirst()
                .map(opt -> Long.parseLong(opt.id()))
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "暂无可用实验室"));
    }

    private SysDeviceModel requireUsableModel(long modelId) {
        SysDeviceModel model = modelMapper.selectById(modelId);
        if (model == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "设备型号不存在");
        }
        if (model.getEnabled() == null || model.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "设备型号已停用，不能登记设备");
        }
        SysDeviceCategory category = categoryMapper.selectById(model.getDeviceCategoryId());
        if (category == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "设备型号所属类别不存在");
        }
        if (category.getEnabled() == null || category.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "设备型号所属类别已停用，不能登记设备");
        }
        return model;
    }

    private static Long parseId(String raw, String field) {
        return Ids.optionalBigintId(raw, field);
    }

    private static long parseRequiredId(String raw, String field) {
        return Ids.requireBigintId(raw, field);
    }

    private static LocalDateTime parseInstant(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        try {
            if (value.length() == 10) {
                return LocalDate.parse(value).atStartOfDay();
            }
            return OffsetDateTime.parse(value).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeParseException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是带时区的 ISO8601 时间（Z 或 ±HH:mm）");
        }
    }
}
