package com.labasset.inbound;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.apply.PersonView;
import com.labasset.audit.AuditLog;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Ids;
import com.labasset.common.Times;
import static com.labasset.common.Strings.blankToNull;
import com.labasset.document.entity.StockInOrder;
import com.labasset.document.entity.StockInOrderItem;
import com.labasset.document.entity.StockRecord;
import com.labasset.document.mapper.StockInOrderItemMapper;
import com.labasset.document.mapper.StockInOrderMapper;
import com.labasset.document.mapper.StockRecordMapper;
import com.labasset.lab.LabService;
import com.labasset.masterdata.entity.Consumable;
import com.labasset.masterdata.entity.SysConsumableCategory;
import com.labasset.masterdata.mapper.ConsumableMapper;
import com.labasset.masterdata.mapper.SysConsumableCategoryMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 入库与库存流水（S33，API-073—075）。
 *
 * <p>一次入库是一个事务：头 + 单行明细 + 库存增加 + 一条正流水 + 留痕 + 幂等结果。
 * 锁序按契约「实验室行 → 品目行」，因此同一实验室的入库与停用、与别处的品目改动都排队。
 * 库存只认 {@code consumable.stock}，流水只认 {@code stock_record}，两边在同一事务里一起变，
 * 所以「有库存无流水」在提交后不可能出现；失败则整笔回滚。
 */
@Service
public class InboundService {

    private static final int MAX_SIZE = 100;
    /** 契约里库存上限：2^53-1，避免前端 JS 数字精度丢失。 */
    private static final long MAX_SAFE_STOCK = 9_007_199_254_740_991L;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final InboundOrderReadMapper readMapper;
    private final StockInOrderMapper orderMapper;
    private final StockInOrderItemMapper itemMapper;
    private final StockRecordMapper recordMapper;
    private final ConsumableMapper consumableMapper;
    private final SysConsumableCategoryMapper categoryMapper;
    private final LabService labService;
    private final AuditLog auditLog;

    public InboundService(InboundOrderReadMapper readMapper,
                          StockInOrderMapper orderMapper,
                          StockInOrderItemMapper itemMapper,
                          StockRecordMapper recordMapper,
                          ConsumableMapper consumableMapper,
                          SysConsumableCategoryMapper categoryMapper,
                          LabService labService,
                          AuditLog auditLog) {
        this.readMapper = readMapper;
        this.orderMapper = orderMapper;
        this.itemMapper = itemMapper;
        this.recordMapper = recordMapper;
        this.consumableMapper = consumableMapper;
        this.categoryMapper = categoryMapper;
        this.labService = labService;
        this.auditLog = auditLog;
    }

    public InboundOrderPageView list(AccessScope scope, InboundOrderQuery query, int page, int size) {
        if (scope.role() == Role.USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员不能查看入库单");
        }
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        String keyword = blankToNull(query.q());
        if (keyword != null && keyword.length() > 100) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "关键词最多 100 个字符");
        }
        Long labId = (query.labId() == null || query.labId().isBlank()) ? null : parseId(query.labId(), "labId");
        Long scopeLabId = null;
        if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
            if (labId != null && !labId.equals(scopeLabId)) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "实验室不存在");
            }
        }
        long total = readMapper.countSearch(scopeLabId, labId, keyword);
        long offset = (long) (safePage - 1) * safeSize;
        List<InboundOrderRow> rows = total == 0
                ? List.of()
                : readMapper.search(scopeLabId, labId, keyword, (int) offset, safeSize);
        return InboundOrderPageView.of(rows.stream().map(this::toView).toList(), safePage, safeSize, total);
    }

    public InboundOrderView get(AccessScope scope, long orderId) {
        return toView(readVisible(scope, orderId));
    }

    @Transactional
    public InboundOrderView create(AccessScope scope, InboundCreateRequest body, String requestId) {
        if (!scope.isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有管理员能登记入库");
        }
        InboundCreateRequest.InboundItemCreateRequest item = body.singleItem();
        long consumableId = parseId(item.consumableId(), "consumableId");
        Long labIdObj = scope.labId();
        if (labIdObj == null) {
            Consumable head = consumableMapper.selectById(consumableId);
            if (head == null || head.getLabId() == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "耗材不存在");
            }
            labIdObj = head.getLabId();
        }
        long labId = labIdObj;

        // 锁序：实验室行（与停用互斥）→ 品目行
        SysLab lab = labService.lockEnabledForNewBusiness(labId);
        Consumable consumable = consumableMapper.selectByIdForUpdate(consumableId);
        if (consumable == null || consumable.getLabId() == null || consumable.getLabId() != labId) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "耗材不存在");
        }
        if (consumable.getEnabled() == null || consumable.getEnabled() != 1) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "该耗材已停用，不能入库");
        }

        long quantity = item.quantity();
        long stockBefore = consumable.getStock() == null ? 0L : consumable.getStock();
        long stockAfter = stockBefore + quantity;
        if (stockAfter > MAX_SAFE_STOCK) {
            throw new BusinessException(ErrorCode.QUANTITY_OVERFLOW,
                    "入库后库存超出可精确表示范围（上限 " + MAX_SAFE_STOCK + "）");
        }

        SysConsumableCategory category = categoryMapper.selectById(consumable.getConsumableCategoryId());
        String categoryName = category == null ? "" : category.getName();
        LocalDateTime postedAt = LocalDateTime.now(ZoneOffset.UTC);

        StockInOrder order = insertOrderWithRetry(lab, scope.userId(), body, postedAt);

        StockInOrderItem line = new StockInOrderItem();
        line.setStockInOrderId(order.getId());
        line.setConsumableId(consumableId);
        line.setQuantity((int) quantity);
        line.setConsumableNameSnapshot(consumable.getName());
        line.setSpecificationSnapshot(consumable.getSpecification());
        line.setUnitSnapshot(consumable.getUnit());
        line.setCategoryNameSnapshot(categoryName);
        itemMapper.insert(line);

        consumableMapper.updateStock(consumableId, stockAfter);

        StockRecord record = new StockRecord();
        record.setConsumableId(consumableId);
        record.setStockInOrderItemId(line.getId());
        record.setDirection("IN");
        record.setQuantityDelta(quantity);
        record.setStockBefore(stockBefore);
        record.setStockAfter(stockAfter);
        record.setOperatedBy(scope.userId());
        record.setOccurredAt(postedAt);
        recordMapper.insert(record);

        Map<String, Object> before = new LinkedHashMap<>();
        before.put("stock", stockBefore);
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("stock", stockAfter);
        after.put("quantity", quantity);
        after.put("unit", consumable.getUnit());
        auditLog.record(scope, requestId, "INBOUND_ORDER_POSTED", "INBOUND_ORDER", order.getId(),
                order.getOrderNo(), labId,
                "入库 " + order.getOrderNo() + "：" + consumable.getName() + " +" + quantity
                        + consumable.getUnit() + "，库存 " + stockBefore + " → " + stockAfter,
                before, after);

        return toView(readVisible(scope, order.getId()));
    }

    private StockInOrder insertOrderWithRetry(SysLab lab, long actor, InboundCreateRequest body, LocalDateTime postedAt) {
        String prefix = "RK-" + postedAt.format(DAY) + "-";
        for (int attempt = 0; attempt < 20; attempt++) {
            long seq = readMapper.countByPrefix(prefix) + 1 + attempt;
            StockInOrder order = new StockInOrder();
            order.setOrderNo(prefix + String.format("%04d", seq));
            order.setLabId(lab.getId());
            order.setLabNameSnapshot(lab.getName());
            order.setPostedBy(actor);
            order.setPostedAt(postedAt);
            order.setSourceNote(body.source().trim());
            order.setRemark(blankToNull(body.remark()));
            try {
                orderMapper.insert(order);
                return order;
            } catch (DuplicateKeyException e) {
                // 并发取号撞唯一键：换下一个序号重试
            }
        }
        throw new BusinessException(ErrorCode.STATE_CONFLICT, "入库单号生成失败，请重试");
    }

    private InboundOrderRow readVisible(AccessScope scope, long orderId) {
        if (scope.role() == Role.USER) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "使用人员不能查看入库单");
        }
        Long scopeLabId = null;
        if (scope.isAssetAdmin()) {
            if (scope.labId() == null) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "资产管理员未绑定实验室");
            }
            scopeLabId = scope.labId();
        }
        InboundOrderRow row = readMapper.find(orderId, scopeLabId);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "入库单不存在");
        }
        return row;
    }

    private InboundOrderView toView(InboundOrderRow row) {
        ConsumableSnapView snapshot = new ConsumableSnapView(
                String.valueOf(row.getConsumableId()),
                row.getItemCode(),
                row.getConsumableName(),
                row.getSpecification(),
                row.getUnit(),
                String.valueOf(row.getCategoryId()),
                row.getCategoryNameSnapshot(),
                String.valueOf(row.getLabId()),
                row.getLabNameSnapshot());
        InboundItemView itemView = new InboundItemView(
                String.valueOf(row.getItemId()),
                String.valueOf(row.getId()),
                snapshot,
                row.getQuantity());
        return new InboundOrderView(
                String.valueOf(row.getId()),
                row.getOrderNo(),
                String.valueOf(row.getLabId()),
                row.getLabNameSnapshot(),
                "POSTED",
                row.getSourceNote(),
                row.getRemark(),
                new PersonView(String.valueOf(row.getOperatorId()), row.getOperatorName()),
                Times.utc(row.getPostedAt()),
                List.of(itemView));
    }

    private long requireOwnLab(AccessScope scope) {
        if (!scope.isAssetAdmin() || scope.labId() == null) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只有资产管理员能登记入库");
        }
        return scope.labId();
    }

    private static Long parseId(String raw, String field) {
        Long value = Ids.optionalCompactPositiveId(raw, field);
        if (value == null) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必填");
        }
        return value;
    }
}