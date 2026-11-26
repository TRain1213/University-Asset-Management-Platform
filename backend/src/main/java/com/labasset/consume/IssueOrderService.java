package com.labasset.consume;

import com.labasset.apply.PersonView;
import com.labasset.audit.AuditLog;
import com.labasset.auth.AccessScope;
import com.labasset.borrow.BorrowService;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Times;
import com.labasset.document.entity.ConsumableApply;
import com.labasset.document.entity.ConsumableApplyItem;
import com.labasset.document.entity.StockIssueOrder;
import com.labasset.document.entity.StockIssueOrderItem;
import com.labasset.document.entity.StockRecord;
import com.labasset.document.mapper.ConsumableApplyItemMapper;
import com.labasset.document.mapper.ConsumableApplyMapper;
import com.labasset.document.mapper.StockIssueOrderItemMapper;
import com.labasset.document.mapper.StockIssueOrderMapper;
import com.labasset.document.mapper.StockRecordMapper;
import com.labasset.inbound.ConsumableSnapView;
import com.labasset.lab.LabService;
import com.labasset.masterdata.entity.Consumable;
import com.labasset.masterdata.mapper.ConsumableMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 耗材一次发放（S35）：按批准量全额出库，扣库并写一条 OUT 流水。
 *
 * <p>锁序：实验室行 → 申请头 → 品目行；重验「已通过且未发放、单位快照一致、启用、库存足够」。
 * 数量不接受客户端指定，一律等于批准量；发放单与申请一 1:1（uq_issue_apply 兜底）。
 */
@Service
public class IssueOrderService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_ORDER_NO_RETRY = 20;

    private final IssueOrderReadMapper readMapper;
    private final ConsumableApplyMapper applyMapper;
    private final ConsumableApplyItemMapper applyItemMapper;
    private final StockIssueOrderMapper issueOrderMapper;
    private final StockIssueOrderItemMapper issueItemMapper;
    private final StockRecordMapper stockRecordMapper;
    private final ConsumableMapper consumableMapper;
    private final LabService labService;
    private final AuditLog auditLog;

    public IssueOrderService(IssueOrderReadMapper readMapper,
                             ConsumableApplyMapper applyMapper,
                             ConsumableApplyItemMapper applyItemMapper,
                             StockIssueOrderMapper issueOrderMapper,
                             StockIssueOrderItemMapper issueItemMapper,
                             StockRecordMapper stockRecordMapper,
                             ConsumableMapper consumableMapper,
                             LabService labService,
                             AuditLog auditLog) {
        this.readMapper = readMapper;
        this.applyMapper = applyMapper;
        this.applyItemMapper = applyItemMapper;
        this.issueOrderMapper = issueOrderMapper;
        this.issueItemMapper = issueItemMapper;
        this.stockRecordMapper = stockRecordMapper;
        this.consumableMapper = consumableMapper;
        this.labService = labService;
        this.auditLog = auditLog;
    }

    @Transactional
    public IssueOrderView issue(AccessScope scope, String applyIdRaw, IssueActionRequest request, String requestId) {
        if (!scope.isAssetAdmin() || scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有本实验室的资产管理员可以发放");
        }
        long applyId = BorrowService.parseId(applyIdRaw, "applyId");

        ConsumableApply peek = applyMapper.selectById(applyId);
        if (peek == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        labService.lockEnabledForNewBusiness(peek.getLabId());

        ConsumableApply header = applyMapper.selectByIdForUpdate(applyId);
        if (header == null || !scope.labId().equals(header.getLabId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "申请单不存在");
        }
        if (!"APPROVED".equals(header.getStatus())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请未通过审核，不能发放");
        }
        if (issueOrderMapper.countByApplyId(applyId) > 0) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请已发放，不能重复发放");
        }

        List<ConsumableApplyItem> lines = applyItemMapper.selectByHeader(applyId);
        if (lines.isEmpty()) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "申请单缺少明细，不能发放");
        }
        ConsumableApplyItem line = lines.get(0);
        if (line.getApprovedQuantity() == null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该申请尚无批准量，不能发放");
        }
        long quantity = line.getApprovedQuantity();

        Consumable item = consumableMapper.selectByIdForUpdate(line.getConsumableId());
        if (item == null) {
            throw new BusinessException(ErrorCode.INVALID_REFERENCE, "耗材品目不存在");
        }
        if (item.getEnabled() == null || item.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该耗材品目已停用，不能发放");
        }
        if (!Objects.equals(item.getUnit(), line.getUnitSnapshot())) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "品目单位与申请时不一致，不能发放");
        }
        long stock = item.getStock() == null ? 0L : item.getStock();
        if (stock < quantity) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK,
                    "库存不足，当前可用 " + stock + " " + item.getUnit());
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        StockIssueOrder order = new StockIssueOrder();
        order.setConsumableApplyId(applyId);
        order.setLabId(header.getLabId());
        order.setLabNameSnapshot(header.getLabNameSnapshot());
        order.setRecipientId(header.getApplicantId());
        order.setRecipientNameSnapshot(header.getApplicantNameSnapshot());
        order.setIssuedBy(scope.userId());
        order.setIssuedAt(now);
        order.setRemark(request == null || request.remark() == null || request.remark().isBlank()
                ? null : request.remark().trim());
        insertWithOrderNo(order);

        StockIssueOrderItem line2 = new StockIssueOrderItem();
        line2.setStockIssueOrderId(order.getId());
        line2.setConsumableApplyItemId(line.getId());
        line2.setConsumableId(item.getId());
        line2.setQuantity((int) quantity);
        line2.setConsumableNameSnapshot(line.getConsumableNameSnapshot());
        line2.setSpecificationSnapshot(line.getSpecificationSnapshot());
        line2.setUnitSnapshot(line.getUnitSnapshot());
        line2.setCategoryNameSnapshot(line.getCategoryNameSnapshot());
        issueItemMapper.insert(line2);

        long stockAfter = stock - quantity;
        consumableMapper.updateStock(item.getId(), stockAfter);

        StockRecord record = new StockRecord();
        record.setConsumableId(item.getId());
        record.setStockIssueOrderItemId(line2.getId());
        record.setDirection("OUT");
        record.setQuantityDelta(-quantity);
        record.setStockBefore(stock);
        record.setStockAfter(stockAfter);
        record.setOperatedBy(scope.userId());
        record.setOccurredAt(now);
        stockRecordMapper.insert(record);

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("stock", stock);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("stock", stockAfter);
        after.put("orderNo", order.getOrderNo());
        after.put("quantity", quantity);
        auditLog.record(scope, requestId, "CONSUMABLE_ISSUED", "CONSUMABLE_APPLY",
                applyId, header.getApplyNo(), header.getLabId(),
                "耗材发放：" + line.getConsumableNameSnapshot() + " × " + quantity + " " + line.getUnitSnapshot()
                        + "（" + order.getOrderNo() + "）",
                before, after);

        return toView(readMapper.find(order.getId()));
    }

    public IssueOrderPageView list(AccessScope scope,
                                   String pageRaw,
                                   String sizeRaw,
                                   String q,
                                   String labIdRaw,
                                   String consumableIdRaw) {
        long page = page(pageRaw);
        int size = size(sizeRaw);
        Long labId = labIdRaw == null || labIdRaw.isBlank() ? null : BorrowService.parseId(labIdRaw, "labId");
        Long consumableId = consumableIdRaw == null || consumableIdRaw.isBlank()
                ? null : BorrowService.parseId(consumableIdRaw, "consumableId");
        if (q != null && q.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "关键词 q 最长 100 个字符");
        }

        Long scopeApplicantId = null;
        Long scopeLabId = null;
        if (scope.isSystemAdmin()) {
            // 全量只读
        } else if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室，无法查看发放单");
            }
            scopeLabId = scope.labId();
        } else {
            scopeApplicantId = scope.userId();
        }

        IssueOrderQuery query = new IssueOrderQuery(scopeApplicantId, scopeLabId, q, labId, consumableId,
                (page - 1) * size, size);
        long total = readMapper.count(query);
        List<IssueOrderView> items = total == 0
                ? List.of()
                : readMapper.search(query).stream().map(this::toView).toList();
        Long quantityTotal = consumableId == null ? null : readMapper.sumQuantity(query);
        return IssueOrderPageView.of(items, page, size, total, quantityTotal);
    }

    public IssueOrderView get(AccessScope scope, String orderIdRaw) {
        long orderId = BorrowService.parseId(orderIdRaw, "orderId");
        IssueOrderRow row = readMapper.find(orderId);
        if (row == null || !visible(scope, orderId, row)) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "发放单不存在");
        }
        return toView(row);
    }

    private boolean visible(AccessScope scope, long orderId, IssueOrderRow row) {
        if (scope.isSystemAdmin()) {
            return true;
        }
        if (scope.isAssetAdmin()) {
            return scope.labId() != null && scope.labId().equals(row.labId);
        }
        // USER：只看本人领用单（领用人就是申请人）
        return scope.userId() != null && scope.userId().equals(row.recipientId);
    }

    private void insertWithOrderNo(StockIssueOrder order) {
        String prefix = "SI-" + LocalDate.now(ZoneOffset.UTC).toString().replace("-", "") + "-";
        for (int attempt = 0; attempt < MAX_ORDER_NO_RETRY; attempt++) {
            long next = issueOrderMapper.countByPrefix(prefix) + 1 + attempt;
            order.setOrderNo(prefix + String.format("%04d", next));
            try {
                issueOrderMapper.insert(order);
                return;
            } catch (DuplicateKeyException e) {
                order.setId(null);
            }
        }
        throw new BusinessException(ErrorCode.STATE_CONFLICT, "单号生成冲突，请稍后重试");
    }

    private IssueOrderView toView(IssueOrderRow row) {
        ConsumableSnapView consumable = new ConsumableSnapView(
                String.valueOf(row.consumableId),
                row.consumableCode,
                row.consumableName,
                row.consumableSpecification,
                row.consumableUnit,
                row.consumableCategoryId == null ? null : String.valueOf(row.consumableCategoryId),
                row.consumableCategoryName,
                String.valueOf(row.labId),
                row.labName);
        IssueItemView item = new IssueItemView(
                String.valueOf(row.itemId),
                String.valueOf(row.id),
                String.valueOf(row.applyItemId),
                consumable,
                row.quantity == null ? 0L : row.quantity.longValue(),
                Times.utc(row.issuedAt));
        return new IssueOrderView(
                String.valueOf(row.id),
                row.orderNo,
                String.valueOf(row.applyId),
                row.applyNo,
                String.valueOf(row.labId),
                row.labName,
                "POSTED",
                new PersonView(String.valueOf(row.recipientId), row.recipientName),
                new PersonView(String.valueOf(row.issuerId), row.issuerName),
                Times.utc(row.issuedAt),
                row.remark,
                row.purpose,
                row.beforeStock,
                row.afterStock,
                List.of(item));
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
}