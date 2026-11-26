package com.labasset.borrow;

import com.labasset.account.entity.Role;
import com.labasset.apply.DeviceSnapView;
import com.labasset.apply.PersonView;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.common.Times;
import com.labasset.device.DeviceAvailability;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 借用记录查询（S28 补的读接口，P14 的数据来源）。
 *
 * <p>只读：借用由 S25 的整单借出写入、由 S27 的归还确认结束，这里不再动任何表。
 * 三个入口共用同一套可见范围：
 * <ul>
 *   <li>{@code /borrows}：仅管理角色，ASSET_ADMIN 限本人实验室，SYSTEM_ADMIN 全量只读；</li>
 *   <li>{@code /me/borrows}：任何角色都只剩「我作为借用人」的那些，管理员也不能借此扩权；</li>
 *   <li>{@code /borrows/{id}}：同上范围，越界按 404，不泄露别人借了什么。</li>
 * </ul>
 */
@Service
public class BorrowService {

    private static final int MAX_PAGE_SIZE = 100;

    private final BorrowReadMapper readMapper;

    public BorrowService(BorrowReadMapper readMapper) {
        this.readMapper = readMapper;
    }

    @Transactional(readOnly = true)
    public BorrowPageView list(AccessScope scope, BorrowQuery query, int page, int size) {
        if (scope.role() == Role.USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员请使用「我的借用」查询");
        }
        Long scopeLabId = null;
        if (!scope.isSystemAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
        }
        return page(null, scopeLabId, query, page, size);
    }

    @Transactional(readOnly = true)
    public BorrowPageView mine(AccessScope scope, BorrowQuery query, int page, int size) {
        return page(scope.userId(), null, query, page, size);
    }

    @Transactional(readOnly = true)
    public BorrowView get(AccessScope scope, long borrowId) {
        BorrowRow row = readMapper.find(borrowId);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "借用记录不存在");
        }
        requireVisible(scope, row);
        return toView(row);
    }

    private BorrowPageView page(Long scopeBorrowerId, Long scopeLabId, BorrowQuery query, int page, int size) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须从 1 开始");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须在 1—" + MAX_PAGE_SIZE + " 之间");
        }
        String state = query.state();
        if (state != null && !"BORROWED".equals(state) && !"RETURN_PENDING".equals(state)
                && !"RETURNED".equals(state)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED,
                    "state 只能是 BORROWED、RETURN_PENDING 或 RETURNED");
        }
        String q = query.q() == null || query.q().isBlank() ? null : query.q().trim();
        if (q != null && q.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "q 最长 100 字");
        }
        Long labId = parseOptionalId(query.labId(), "实验室");
        Long deviceId = parseOptionalId(query.deviceId(), "设备");

        long offset = (long) (page - 1) * size;
        long total = readMapper.count(scopeBorrowerId, scopeLabId, q, labId, deviceId, state);
        List<BorrowRow> rows = total == 0
                ? List.of()
                : readMapper.search(scopeBorrowerId, scopeLabId, q, labId, deviceId, state, (int) offset, size);
        List<BorrowView> items = new ArrayList<>(rows.size());
        for (BorrowRow row : rows) {
            items.add(toView(row));
        }
        return BorrowPageView.of(items, page, size, total);
    }

    private void requireVisible(AccessScope scope, BorrowRow row) {
        if (scope.isSystemAdmin()) {
            return;
        }
        if (scope.isAssetAdmin()) {
            if (scope.labId() == null || !scope.labId().equals(row.getLabId())) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "借用记录不存在");
            }
            return;
        }
        if (!scope.userId().equals(row.getBorrowerId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "借用记录不存在");
        }
    }

    private BorrowView toView(BorrowRow row) {
        DeviceSnapView device = new DeviceSnapView(
                String.valueOf(row.getDeviceId()),
                row.getAssetNo(),
                row.getDeviceName(),
                String.valueOf(row.getLabId()),
                row.getLabName(),
                row.getCategoryId() == null ? null : String.valueOf(row.getCategoryId()),
                row.getCategoryName(),
                row.getModelName(),
                row.getSpecification());
        PersonView borrower = row.getBorrowerId() == null
                ? null
                : new PersonView(String.valueOf(row.getBorrowerId()), row.getBorrowerName());
        PersonView lender = row.getLenderId() == null
                ? null
                : new PersonView(String.valueOf(row.getLenderId()), row.getLenderName());
        DeviceAvailability availability = DeviceAvailability.of(factsOf(row));
        return new BorrowView(
                String.valueOf(row.getId()),
                String.valueOf(row.getApplyId()),
                row.getApplyNo(),
                String.valueOf(row.getApplyItemId()),
                String.valueOf(row.getLabId()),
                device,
                borrower,
                lender,
                row.getBorrowedAt() == null ? null : Times.utc(row.getBorrowedAt()),
                row.getEndedAt() == null ? null : Times.utc(row.getEndedAt()),
                row.getExpectedReturnAt() == null ? null : Times.utc(row.getExpectedReturnAt()),
                row.getState(),
                row.getReturnId() == null ? null : String.valueOf(row.getReturnId()),
                availability.borrowState(),
                availability.repairRestricted(),
                availability.canBorrow(),
                availability.displayStatus());
    }

    private static com.labasset.device.DeviceFacts factsOf(BorrowRow row) {
        com.labasset.device.DeviceFacts facts = new com.labasset.device.DeviceFacts();
        facts.setActiveBorrows(row.getActiveBorrows());
        facts.setPendingReturns(row.getPendingReturns());
        facts.setOpenReports(row.getOpenReports());
        facts.setRestrictFlag(row.getRestrictFlag());
        facts.setLabEnabled(row.getLabEnabled());
        facts.setModelEnabled(row.getModelEnabled());
        facts.setCategoryEnabled(row.getCategoryEnabled());
        return facts;
    }

    /** 路径参数用的 ID 解析：借用的三个入口都要这一份。 */
    public static long parseId(String raw, String field) {
        return Ids.requireDigitId(raw, field);
    }

    private static Long parseOptionalId(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return Ids.requireDigitId(raw, field);
    }
}
