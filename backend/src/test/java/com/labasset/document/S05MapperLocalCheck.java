package com.labasset.document;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.document.entity.AuditRecord;
import com.labasset.document.entity.ConsumableApply;
import com.labasset.document.entity.ConsumableApplyItem;
import com.labasset.document.entity.DeviceApply;
import com.labasset.document.entity.DeviceApplyItem;
import com.labasset.document.entity.StockInOrder;
import com.labasset.document.entity.StockInOrderItem;
import com.labasset.document.entity.StockIssueOrder;
import com.labasset.document.entity.StockIssueOrderItem;
import com.labasset.document.entity.StockRecord;
import com.labasset.document.mapper.AuditRecordMapper;
import com.labasset.document.mapper.ConsumableApplyItemMapper;
import com.labasset.document.mapper.ConsumableApplyMapper;
import com.labasset.document.mapper.DeviceApplyItemMapper;
import com.labasset.document.mapper.DeviceApplyMapper;
import com.labasset.document.mapper.StockInOrderItemMapper;
import com.labasset.document.mapper.StockInOrderMapper;
import com.labasset.document.mapper.StockIssueOrderItemMapper;
import com.labasset.document.mapper.StockIssueOrderMapper;
import com.labasset.document.mapper.StockRecordMapper;
import com.labasset.masterdata.entity.AssetDevice;
import com.labasset.masterdata.entity.Consumable;
import com.labasset.masterdata.entity.SysConsumableCategory;
import com.labasset.masterdata.entity.SysDeviceCategory;
import com.labasset.masterdata.entity.SysDeviceModel;
import com.labasset.masterdata.mapper.AssetDeviceMapper;
import com.labasset.masterdata.mapper.ConsumableMapper;
import com.labasset.masterdata.mapper.SysConsumableCategoryMapper;
import com.labasset.masterdata.mapper.SysDeviceCategoryMapper;
import com.labasset.masterdata.mapper.SysDeviceModelMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * S05 的 Mapper 本机自检：连真实隔离库 lab_asset_dev，整段放在事务里跑完回滚，不留数据。
 *
 * 覆盖验收要求：明细孤儿引用被拒、入库单与发放单各自可查询、流水变动量与前后余额约束生效。
 * 故意不叫 *Test，默认 mvn test 不执行；需要时显式跑：
 *   mvn -B test -Dtest=S05MapperLocalCheck
 */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class S05MapperLocalCheck {

    @Autowired private SysLabMapper labMapper;
    @Autowired private SysUserMapper userMapper;
    @Autowired private SysDeviceCategoryMapper deviceCategoryMapper;
    @Autowired private SysConsumableCategoryMapper consumableCategoryMapper;
    @Autowired private SysDeviceModelMapper deviceModelMapper;
    @Autowired private AssetDeviceMapper assetDeviceMapper;
    @Autowired private ConsumableMapper consumableMapper;
    @Autowired private DeviceApplyMapper deviceApplyMapper;
    @Autowired private DeviceApplyItemMapper deviceApplyItemMapper;
    @Autowired private ConsumableApplyMapper consumableApplyMapper;
    @Autowired private ConsumableApplyItemMapper consumableApplyItemMapper;
    @Autowired private StockInOrderMapper stockInOrderMapper;
    @Autowired private StockInOrderItemMapper stockInOrderItemMapper;
    @Autowired private StockIssueOrderMapper stockIssueOrderMapper;
    @Autowired private StockIssueOrderItemMapper stockIssueOrderItemMapper;
    @Autowired private StockRecordMapper stockRecordMapper;
    @Autowired private AuditRecordMapper auditRecordMapper;
    @Autowired private JdbcTemplate jdbcTemplate;

    private static LocalDateTime utc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    @Test
    void documentsAndLedgerAgainstRealDatabase() {
        assertEquals("+00:00", jdbcTemplate.queryForObject("SELECT @@session.time_zone", String.class));

        // 前置：实验室、账号、设备与耗材
        SysLab lab = new SysLab();
        lab.setLabCode("IT-S05-LAB");
        lab.setName("S05 自检实验室");
        labMapper.insert(lab);

        SysUser user = new SysUser();
        user.setUsername("it.s05.01");
        user.setPasswordHash("$2a$10$NOTAREALHASHUSEDONLYINLOCALCHECKxxxxxxxxxxxxxxxxxxxxxxxxxxxxx");
        user.setDisplayName("S05 自检账号");
        user.setRole(Role.USER);
        userMapper.insert(user);
        Long uid = user.getId();

        SysDeviceCategory dcat = new SysDeviceCategory();
        dcat.setCategoryCode("IT-S05-DCAT");
        dcat.setName("S05 设备类别");
        dcat.setCreatedBy(uid);
        deviceCategoryMapper.insert(dcat);

        SysDeviceModel model = new SysDeviceModel();
        model.setModelCode("IT-S05-MODEL");
        model.setName("S05 型号");
        model.setDeviceCategoryId(dcat.getId());
        model.setCreatedBy(uid);
        deviceModelMapper.insert(model);

        AssetDevice device = new AssetDevice();
        device.setAssetNo("IT-S05-DEV-0001");
        device.setName("S05 设备");
        device.setLabId(lab.getId());
        device.setDeviceModelId(model.getId());
        device.setCreatedBy(uid);
        assetDeviceMapper.insert(device);

        SysConsumableCategory ccat = new SysConsumableCategory();
        ccat.setCategoryCode("IT-S05-CCAT");
        ccat.setName("S05 耗材类别");
        ccat.setCreatedBy(uid);
        consumableCategoryMapper.insert(ccat);

        Consumable item = new Consumable();
        item.setItemCode("IT-S05-ITEM-0001");
        item.setName("S05 耗材");
        item.setLabId(lab.getId());
        item.setConsumableCategoryId(ccat.getId());
        item.setSpecification("500ml");
        item.setUnit("瓶");
        item.setStock(10L);
        item.setCreatedBy(uid);
        consumableMapper.insert(item);

        // 1. 设备申请单与明细
        DeviceApply dApply = new DeviceApply();
        dApply.setApplyNo("IT-S05-DA-0001");
        dApply.setApplicantId(uid);
        dApply.setLabId(lab.getId());
        dApply.setApplicantNameSnapshot("S05 自检账号");
        dApply.setLabNameSnapshot(lab.getName());
        dApply.setPurpose("S05 自检用途");
        dApply.setStatus("PENDING");
        dApply.setSubmittedAt(utc());
        dApply.setExpectedReturnAt(utc().plusDays(1));
        deviceApplyMapper.insert(dApply);

        DeviceApplyItem dItem = new DeviceApplyItem();
        dItem.setDeviceApplyId(dApply.getId());
        dItem.setLineNo(1);
        dItem.setAssetDeviceId(device.getId());
        dItem.setAssetNoSnapshot(device.getAssetNo());
        dItem.setDeviceNameSnapshot(device.getName());
        dItem.setModelNameSnapshot(model.getName());
        dItem.setCategoryNameSnapshot(dcat.getName());
        deviceApplyItemMapper.insert(dItem);
        assertEquals(1, deviceApplyItemMapper.selectByHeader(dApply.getId()).size());

        // 2. 孤儿明细被外键拒绝
        expectConstraint("fk_dai_header", () -> {
            DeviceApplyItem orphan = new DeviceApplyItem();
            orphan.setDeviceApplyId(999999L);
            orphan.setLineNo(1);
            orphan.setAssetDeviceId(device.getId());
            orphan.setAssetNoSnapshot(device.getAssetNo());
            orphan.setDeviceNameSnapshot(device.getName());
            orphan.setModelNameSnapshot(model.getName());
            orphan.setCategoryNameSnapshot(dcat.getName());
            deviceApplyItemMapper.insert(orphan);
        });

        // 3. 耗材申请单与明细
        ConsumableApply cApply = new ConsumableApply();
        cApply.setApplyNo("IT-S05-CA-0001");
        cApply.setApplicantId(uid);
        cApply.setLabId(lab.getId());
        cApply.setApplicantNameSnapshot("S05 自检账号");
        cApply.setLabNameSnapshot(lab.getName());
        cApply.setPurpose("S05 自检领用");
        cApply.setStatus("PENDING");
        cApply.setSubmittedAt(utc());
        consumableApplyMapper.insert(cApply);

        ConsumableApplyItem cItem = new ConsumableApplyItem();
        cItem.setConsumableApplyId(cApply.getId());
        cItem.setConsumableId(item.getId());
        cItem.setAppliedQuantity(3);
        cItem.setConsumableNameSnapshot(item.getName());
        cItem.setSpecificationSnapshot(item.getSpecification());
        cItem.setUnitSnapshot(item.getUnit());
        cItem.setCategoryNameSnapshot(ccat.getName());
        consumableApplyItemMapper.insert(cItem);

        // 4. 入库单可查询（按单号与按主键）
        StockInOrder inOrder = new StockInOrder();
        inOrder.setOrderNo("IT-S05-IN-0001");
        inOrder.setLabId(lab.getId());
        inOrder.setLabNameSnapshot(lab.getName());
        inOrder.setPostedBy(uid);
        inOrder.setPostedAt(utc());
        inOrder.setSourceNote("S05 自检入库");
        stockInOrderMapper.insert(inOrder);

        StockInOrderItem inItem = new StockInOrderItem();
        inItem.setStockInOrderId(inOrder.getId());
        inItem.setConsumableId(item.getId());
        inItem.setQuantity(10);
        inItem.setConsumableNameSnapshot(item.getName());
        inItem.setSpecificationSnapshot(item.getSpecification());
        inItem.setUnitSnapshot(item.getUnit());
        inItem.setCategoryNameSnapshot(ccat.getName());
        stockInOrderItemMapper.insert(inItem);

        StockInOrder loadedIn = stockInOrderMapper.selectByOrderNo("IT-S05-IN-0001");
        assertNotNull(loadedIn, "入库单应能按单号查到");
        assertEquals(inOrder.getId(), loadedIn.getId());
        assertEquals(1, stockInOrderItemMapper.selectByHeader(loadedIn.getId()).size());

        // 5. 发放单可查询（按来源申请单）
        StockIssueOrder outOrder = new StockIssueOrder();
        outOrder.setOrderNo("IT-S05-IS-0001");
        outOrder.setConsumableApplyId(cApply.getId());
        outOrder.setLabId(lab.getId());
        outOrder.setLabNameSnapshot(lab.getName());
        outOrder.setRecipientId(uid);
        outOrder.setRecipientNameSnapshot("S05 自检账号");
        outOrder.setIssuedBy(uid);
        outOrder.setIssuedAt(utc());
        stockIssueOrderMapper.insert(outOrder);

        StockIssueOrderItem outItem = new StockIssueOrderItem();
        outItem.setStockIssueOrderId(outOrder.getId());
        outItem.setConsumableApplyItemId(cItem.getId());
        outItem.setConsumableId(item.getId());
        outItem.setQuantity(3);
        outItem.setConsumableNameSnapshot(item.getName());
        outItem.setSpecificationSnapshot(item.getSpecification());
        outItem.setUnitSnapshot(item.getUnit());
        outItem.setCategoryNameSnapshot(ccat.getName());
        stockIssueOrderItemMapper.insert(outItem);

        assertEquals(1, stockIssueOrderMapper.selectByConsumableApplyId(cApply.getId()).size(),
                "发放单应能按来源申请单查到");
        assertEquals(1, stockIssueOrderItemMapper.selectByHeader(outOrder.getId()).size());

        // 6. 流水：变动量与前后余额自洽时允许写入
        StockRecord inRecord = new StockRecord();
        inRecord.setConsumableId(item.getId());
        inRecord.setStockInOrderItemId(inItem.getId());
        inRecord.setDirection("IN");
        inRecord.setQuantityDelta(10L);
        inRecord.setStockBefore(0L);
        inRecord.setStockAfter(10L);
        inRecord.setOperatedBy(uid);
        inRecord.setOccurredAt(utc());
        stockRecordMapper.insert(inRecord);
        assertTrue(stockRecordMapper.selectByConsumableId(item.getId()).size() >= 1);

        StockRecord outRecord = new StockRecord();
        outRecord.setConsumableId(item.getId());
        outRecord.setStockIssueOrderItemId(outItem.getId());
        outRecord.setDirection("OUT");
        outRecord.setQuantityDelta(-3L);
        outRecord.setStockBefore(10L);
        outRecord.setStockAfter(7L);
        outRecord.setOperatedBy(uid);
        outRecord.setOccurredAt(utc());
        stockRecordMapper.insert(outRecord);

        // 7. 余额不自洽被拒
        expectConstraint("ck_stock_balance", () -> {
            StockRecord bad = new StockRecord();
            bad.setConsumableId(item.getId());
            bad.setStockInOrderItemId(inItem.getId());
            bad.setDirection("IN");
            bad.setQuantityDelta(10L);
            bad.setStockBefore(0L);
            bad.setStockAfter(9L);
            bad.setOperatedBy(uid);
            bad.setOccurredAt(utc());
            stockRecordMapper.insert(bad);
        });

        // 8. 方向与来源不匹配被拒（IN 却挂了发放明细）
        expectConstraint("ck_stock_direction", () -> {
            StockRecord bad = new StockRecord();
            bad.setConsumableId(item.getId());
            bad.setStockIssueOrderItemId(outItem.getId());
            bad.setDirection("IN");
            bad.setQuantityDelta(3L);
            bad.setStockBefore(7L);
            bad.setStockAfter(10L);
            bad.setOperatedBy(uid);
            bad.setOccurredAt(utc());
            stockRecordMapper.insert(bad);
        });

        // 9. 入库明细孤儿引用被拒
        expectConstraint("fk_ini_header", () -> {
            StockInOrderItem orphan = new StockInOrderItem();
            orphan.setStockInOrderId(999999L);
            orphan.setConsumableId(item.getId());
            orphan.setQuantity(1);
            orphan.setConsumableNameSnapshot(item.getName());
            orphan.setSpecificationSnapshot(item.getSpecification());
            orphan.setUnitSnapshot(item.getUnit());
            orphan.setCategoryNameSnapshot(ccat.getName());
            stockInOrderItemMapper.insert(orphan);
        });

        // 10. 审核记录必须恰好指向一种单据
        AuditRecord audit = new AuditRecord();
        audit.setDeviceApplyId(dApply.getId());
        audit.setReviewerId(uid);
        audit.setDecision("APPROVED");
        audit.setReason("S05 自检通过");
        audit.setReviewedAt(utc());
        auditRecordMapper.insert(audit);
        assertEquals(1, auditRecordMapper.selectByDeviceApplyId(dApply.getId()).size());

        expectConstraint("ck_audit_target_xor", () -> {
            AuditRecord both = new AuditRecord();
            both.setDeviceApplyId(dApply.getId());
            both.setConsumableApplyId(cApply.getId());
            both.setReviewerId(uid);
            both.setDecision("APPROVED");
            both.setReviewedAt(utc());
            auditRecordMapper.insert(both);
        });
    }

    private static void expectConstraint(String token, org.junit.jupiter.api.function.Executable executable) {
        Throwable thrown = assertThrows(DataAccessException.class, executable);
        assertTrue(thrown.getMessage() != null && thrown.getMessage().contains(token),
                "异常信息应包含 " + token + "，实际：" + thrown.getMessage());
    }
}