package com.labasset.masterdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.masterdata.entity.AssetDevice;
import com.labasset.masterdata.entity.Consumable;
import com.labasset.masterdata.entity.LedgerEntry;
import com.labasset.masterdata.entity.SysConsumableCategory;
import com.labasset.masterdata.entity.SysDeviceCategory;
import com.labasset.masterdata.entity.SysDeviceModel;
import com.labasset.masterdata.mapper.AssetDeviceMapper;
import com.labasset.masterdata.mapper.ConsumableMapper;
import com.labasset.masterdata.mapper.LedgerEntryMapper;
import com.labasset.masterdata.mapper.SysConsumableCategoryMapper;
import com.labasset.masterdata.mapper.SysDeviceCategoryMapper;
import com.labasset.masterdata.mapper.SysDeviceModelMapper;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * S04 的 Mapper 本机自检：连真实隔离库 lab_asset_dev，整段放在事务里跑完回滚，不留数据。
 *
 * 故意不叫 *Test，默认 mvn test 不执行；需要时显式跑：
 *   mvn -B test -Dtest=MasterdataMapperTest
 */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class MasterdataMapperTest {

    @Autowired
    private SysLabMapper labMapper;

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private SysDeviceCategoryMapper deviceCategoryMapper;

    @Autowired
    private SysConsumableCategoryMapper consumableCategoryMapper;

    @Autowired
    private SysDeviceModelMapper deviceModelMapper;

    @Autowired
    private AssetDeviceMapper assetDeviceMapper;

    @Autowired
    private ConsumableMapper consumableMapper;

    @Autowired
    private LedgerEntryMapper ledgerEntryMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void masterDataRoundTripAgainstRealDatabase() {
        // 0. 连接必须固定在 +00:00
        assertEquals("+00:00", jdbcTemplate.queryForObject("SELECT @@session.time_zone", String.class));

        // 1. 前置：实验室与账号（沿用 S03 的 Mapper，本事务内回滚）
        SysLab lab = new SysLab();
        lab.setLabCode("IT-S04-LAB");
        lab.setName("S04 自检实验室");
        assertEquals(1, labMapper.insert(lab));

        SysUser user = new SysUser();
        user.setUsername("it.s04.01");
        user.setPasswordHash("$2a$10$NOTAREALHASHUSEDONLYINLOCALCHECKxxxxxxxxxxxxxxxxxxxxxxxxxxxxx");
        user.setDisplayName("S04 自检账号");
        user.setRole(Role.USER);
        assertEquals(1, userMapper.insert(user));
        Long uid = user.getId();

        // 2. 设备类别与耗材类别
        SysDeviceCategory devCat = new SysDeviceCategory();
        devCat.setCategoryCode("IT-S04-DCAT");
        devCat.setName("S04 设备类别");
        devCat.setCreatedBy(uid);
        assertEquals(1, deviceCategoryMapper.insert(devCat));
        SysDeviceCategory loadedDevCat = deviceCategoryMapper.selectByCode("IT-S04-DCAT");
        assertNotNull(loadedDevCat);
        assertEquals(1, loadedDevCat.getEnabled(), "enabled 应由数据库默认值补 1");
        assertEquals(1, deviceCategoryMapper.countByCode("IT-S04-DCAT"));

        SysConsumableCategory conCat = new SysConsumableCategory();
        conCat.setCategoryCode("IT-S04-CCAT");
        conCat.setName("S04 耗材类别");
        conCat.setCreatedBy(uid);
        assertEquals(1, consumableCategoryMapper.insert(conCat));
        assertNotNull(consumableCategoryMapper.selectById(conCat.getId()));

        // 3. 设备型号（引用设备类别）
        SysDeviceModel model = new SysDeviceModel();
        model.setModelCode("IT-S04-MODEL");
        model.setName("S04 型号");
        model.setDeviceCategoryId(devCat.getId());
        model.setCreatedBy(uid);
        assertEquals(1, deviceModelMapper.insert(model));
        SysDeviceModel loadedModel = deviceModelMapper.selectByCode("IT-S04-MODEL");
        assertNotNull(loadedModel);
        assertEquals(devCat.getId(), loadedModel.getDeviceCategoryId());

        // 4. 单件设备（引用实验室与型号）
        AssetDevice device = new AssetDevice();
        device.setAssetNo("IT-S04-DEV-0001");
        device.setName("S04 设备");
        device.setLabId(lab.getId());
        device.setDeviceModelId(model.getId());
        device.setCreatedBy(uid);
        assertEquals(1, assetDeviceMapper.insert(device));
        AssetDevice loadedDevice = assetDeviceMapper.selectByAssetNo("IT-S04-DEV-0001");
        assertNotNull(loadedDevice);
        assertEquals(0, loadedDevice.getRestrictFlag(), "restrict_flag 默认 0");
        assertEquals(model.getId(), loadedDevice.getDeviceModelId());
        assertEquals(1, assetDeviceMapper.countByAssetNo("IT-S04-DEV-0001"));

        // 5. 耗材品目（引用耗材类别，库存余额 10）
        Consumable item = new Consumable();
        item.setItemCode("IT-S04-ITEM-0001");
        item.setName("S04 耗材");
        item.setLabId(lab.getId());
        item.setConsumableCategoryId(conCat.getId());
        item.setSpecification("500ml");
        item.setUnit("瓶");
        item.setStock(10L);
        item.setWarningThreshold(2L);
        item.setCreatedBy(uid);
        assertEquals(1, consumableMapper.insert(item));
        Consumable loadedItem = consumableMapper.selectByItemCode("IT-S04-ITEM-0001");
        assertNotNull(loadedItem);
        assertEquals(10L, loadedItem.getStock());
        assertEquals("瓶", loadedItem.getUnit());

        // 6. 台账：一条设备、一条耗材，各自恰好指向一种资产
        LedgerEntry deviceLedger = new LedgerEntry();
        deviceLedger.setAssetDeviceId(device.getId());
        deviceLedger.setResponsibleUserId(uid);
        deviceLedger.setMaintainedBy(uid);
        deviceLedger.setMaintainedAt(LocalDateTime.now(ZoneOffset.UTC));
        assertEquals(1, ledgerEntryMapper.insert(deviceLedger));
        assertNull(ledgerEntryMapper.selectByAssetDeviceId(device.getId()).getConsumableId());

        LedgerEntry itemLedger = new LedgerEntry();
        itemLedger.setConsumableId(item.getId());
        itemLedger.setResponsibleUserId(uid);
        itemLedger.setMaintainedBy(uid);
        itemLedger.setMaintainedAt(LocalDateTime.now(ZoneOffset.UTC));
        assertEquals(1, ledgerEntryMapper.insert(itemLedger));
        assertNull(ledgerEntryMapper.selectByConsumableId(item.getId()).getAssetDeviceId());

        // 7. 负例：资产编号唯一
        throwAndExpect(DuplicateKeyException.class, "uq_device_asset_no", () -> {
            AssetDevice dup = new AssetDevice();
            dup.setAssetNo("IT-S04-DEV-0001");
            dup.setName("重复编号");
            dup.setLabId(lab.getId());
            dup.setDeviceModelId(model.getId());
            dup.setCreatedBy(uid);
            assetDeviceMapper.insert(dup);
        });

        // 8. 负例：库存不能为负
        throwAndExpect(DataAccessException.class, "ck_consumable_stock", () -> {
            Consumable neg = new Consumable();
            neg.setItemCode("IT-S04-ITEM-NEG");
            neg.setName("负库存");
            neg.setLabId(lab.getId());
            neg.setConsumableCategoryId(conCat.getId());
            neg.setSpecification("1ml");
            neg.setUnit("瓶");
            neg.setStock(-1L);
            neg.setCreatedBy(uid);
            consumableMapper.insert(neg);
        });

        // 9. 负例：型号引用必须有效
        throwAndExpect(DataAccessException.class, "fk_device_model", () -> {
            AssetDevice bad = new AssetDevice();
            bad.setAssetNo("IT-S04-DEV-0002");
            bad.setName("坏型号");
            bad.setLabId(lab.getId());
            bad.setDeviceModelId(999999L);
            bad.setCreatedBy(uid);
            assetDeviceMapper.insert(bad);
        });

        // 10. 负例：台账不能同时指向设备与耗材
        throwAndExpect(DataAccessException.class, "ck_ledger_target_xor", () -> {
            LedgerEntry both = new LedgerEntry();
            both.setAssetDeviceId(device.getId());
            both.setConsumableId(item.getId());
            both.setMaintainedBy(uid);
            both.setMaintainedAt(LocalDateTime.now(ZoneOffset.UTC));
            ledgerEntryMapper.insert(both);
        });

        // 11. 负例：台账不能两者都不指
        throwAndExpect(DataAccessException.class, "ck_ledger_target_xor", () -> {
            LedgerEntry none = new LedgerEntry();
            none.setMaintainedBy(uid);
            none.setMaintainedAt(LocalDateTime.now(ZoneOffset.UTC));
            ledgerEntryMapper.insert(none);
        });
    }

    /** 断言抛出指定异常类型，且异常信息指向某个数据库约束。 */
    private static void throwAndExpect(Class<? extends Throwable> type, String constraintToken,
                                       org.junit.jupiter.api.function.Executable executable) {
        Throwable thrown = assertThrows(type, executable);
        assertTrue(thrown.getMessage() != null && thrown.getMessage().contains(constraintToken),
                "异常信息应包含 " + constraintToken + "，实际：" + thrown.getMessage());
    }
}