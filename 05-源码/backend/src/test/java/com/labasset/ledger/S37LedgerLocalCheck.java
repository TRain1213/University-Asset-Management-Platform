package com.labasset.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S37 本机真库核对：台账条目维护（责任人与台账备注）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不碰真库；显式执行：
 * {@code mvn -B test -Dtest=S37LedgerLocalCheck -Dsurefire.failIfNoSpecifiedTests=false}。
 *
 * <p>对应施工单自检：维护后重新查询可见新值；台账页无法改写保管位置与在用状态；台账维护不改写耗材库存。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S37LedgerLocalCheck {

    private static final String PREFIX = "s37check.";
    private static final String DEVICE_CODE = "S37C-D1";
    private static final String CONSUMABLE_CODE = "S37C-C1";
    private static final String MODEL_CODE = "S37C-M1";
    private static final String LAB2 = "S37C-LAB2";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S37Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long labId;
    private long categoryId;
    private long consumableCategoryId;
    private long modelId;
    private long deviceId;
    private long consumableId;
    private long deviceEntryId;
    private long consumableEntryId;
    private long keeperId;
    private long outsiderId;
    private Login admin;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        consumableCategoryId = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = 'DEMO-CON-CAT-01'", Long.class);

        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, ?, 1)", LAB2, "S37 第二实验室");
        admin = registerAs(PREFIX + "admin" + tail(), "ASSET_ADMIN", labId);
        keeperId = registerAs(PREFIX + "keeper" + tail(), "USER", labId).userId;
        long lab2 = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, LAB2);
        outsiderId = registerAs(PREFIX + "out" + tail(), "USER", lab2).userId;

        modelId = createModel();
        deviceId = createDevice();
        consumableId = createConsumable();
        deviceEntryId = entryIdOf("DEVICE", DEVICE_CODE);
        consumableEntryId = entryIdOf("CONSUMABLE", CONSUMABLE_CODE);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("UPDATE sys_user SET enabled = 1 WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE sr FROM stock_record sr JOIN consumable c ON c.id = sr.consumable_id WHERE c.item_code LIKE 'S37C-%'");
        jdbc.update("DELETE i FROM stock_in_order_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE 'S37C-%'");
        jdbc.update("DELETE o FROM stock_in_order o WHERE o.posted_by IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE e FROM ledger_entry e LEFT JOIN asset_device d ON d.id = e.asset_device_id "
                + "LEFT JOIN consumable c ON c.id = e.consumable_id "
                + "WHERE d.asset_no LIKE 'S37C-%' OR c.item_code LIKE 'S37C-%'");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE 'S37C-%'");
        jdbc.update("DELETE FROM consumable WHERE item_code LIKE 'S37C-%'");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE 'S37C-%'");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code = ?", LAB2);
    }

    @Test
    void maintainKeeperAndRemarkThenReadBack() throws Exception {
        JsonNode before = getJson(admin, "/api/v1/ledger-entries/" + deviceEntryId);
        assertEquals("DEVICE", before.path("assetType").asText());
        assertTrue(before.path("keeper").isNull(), "设备登记时没有责任人");
        assertNotNull(before.path("device").path("displayStatus").asText());

        JsonNode updated = putJson(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":\"" + keeperId + "\",\"remark\":\"S37 由管理员指定责任人\"}", 200);
        assertEquals(keeperId, updated.path("keeper").path("userId").asLong());
        assertEquals(displayNameOf(keeperId), updated.path("keeper").path("name").asText(), "责任人名取当前显示名");
        assertEquals("S37 由管理员指定责任人", updated.path("remark").asText());

        JsonNode reread = getJson(admin, "/api/v1/ledger-entries/" + deviceEntryId);
        assertEquals("S37 由管理员指定责任人", reread.path("remark").asText(), "维护后重新查询必须看到新值");
        assertEquals(keeperId, reread.path("keeper").path("userId").asLong());

        // 清空：两个字段都可以回到 null
        JsonNode cleared = putJson(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":null,\"remark\":null}", 200);
        assertTrue(cleared.path("keeper").isNull());
        assertTrue(cleared.path("remark").isNull());
    }

    @Test
    void ledgerCannotRewriteLocationOrStatus() throws Exception {
        assertEquals(422, putJsonRaw(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":null,\"remark\":null,\"storageLocation\":\"三楼\"}").getResponse().getStatus(),
                "保管位置是设备主数据，台账不能写");
        assertEquals(422, putJsonRaw(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":null,\"remark\":null,\"displayStatus\":\"AVAILABLE\"}").getResponse().getStatus(),
                "在用状态由业务事实现算，台账不能写");
        assertEquals(422, putJsonRaw(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"remark\":\"只有备注\"}").getResponse().getStatus(),
                "keeperId 必传（可传 null）");

        JsonNode after = getJson(admin, "/api/v1/ledger-entries/" + deviceEntryId);
        assertEquals("S37 三楼库房", after.path("device").path("storageLocation").asText(),
                "保管位置仍是设备主数据里的值，台账写不进去");
    }

    @Test
    void updatingLedgerLeavesStockAndDeviceStatusAlone() throws Exception {
        long stockBefore = jdbc.queryForObject("SELECT stock FROM consumable WHERE id = ?", Long.class, consumableId);
        String deviceStatusBefore = getJson(admin, "/api/v1/ledger-entries/" + deviceEntryId)
                .path("device").path("displayStatus").asText();

        putJson(admin, "/api/v1/ledger-entries/" + consumableEntryId,
                "{\"keeperId\":\"" + keeperId + "\",\"remark\":\"耗材台账备注\"}", 200);
        putJson(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":\"" + keeperId + "\",\"remark\":\"设备台账备注\"}", 200);

        assertEquals(stockBefore, jdbc.queryForObject("SELECT stock FROM consumable WHERE id = ?", Long.class, consumableId),
                "台账维护不改写耗材库存");
        assertEquals(deviceStatusBefore, getJson(admin, "/api/v1/ledger-entries/" + deviceEntryId)
                .path("device").path("displayStatus").asText(), "台账维护不改写设备在用状态");
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM biz_log WHERE action = 'LEDGER_UPDATED' AND actor_id = ?",
                Integer.class, admin.userId), "两次维护各写一条留痕");
    }

    @Test
    void keeperMustBeEnabledUserOfSameLab() throws Exception {
        assertEquals(409, putJsonRaw(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":\"" + outsiderId + "\",\"remark\":null}").getResponse().getStatus(),
                "别的实验室的人不能当本台账责任人");
        assertEquals(409, putJsonRaw(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":\"999999\",\"remark\":null}").getResponse().getStatus(), "不存在的人不能当责任人");

        jdbc.update("UPDATE sys_user SET enabled = 0 WHERE id = ?", keeperId);
        assertEquals(409, putJsonRaw(admin, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":\"" + keeperId + "\",\"remark\":null}").getResponse().getStatus(),
                "停用的人不能当责任人");
        jdbc.update("UPDATE sys_user SET enabled = 1 WHERE id = ?", keeperId);
    }

    @Test
    void roleScopeAndListFilters() throws Exception {
        Login user = login(keeperUsername(), PASSWORD);
        assertEquals(403, getRaw(user, "/api/v1/ledger-entries").getResponse().getStatus(), "USER 无台账权限");

        Login sys = registerAs(PREFIX + "sys" + tail(), "SYSTEM_ADMIN", null);
        MvcResult sysList = getRaw(sys, "/api/v1/ledger-entries", "assetType", "CONSUMABLE");
        assertEquals(200, sysList.getResponse().getStatus(), "系统管理员可读");
        assertEquals(403, putJsonRaw(sys, "/api/v1/ledger-entries/" + deviceEntryId,
                "{\"keeperId\":null,\"remark\":null}").getResponse().getStatus(), "系统管理员只读");

        JsonNode byAssetNo = getJson(admin, "/api/v1/ledger-entries", "q", DEVICE_CODE);
        assertEquals(1, byAssetNo.path("total").asLong(), "q 命中设备资产编号");
        JsonNode byCode = getJson(admin, "/api/v1/ledger-entries", "q", CONSUMABLE_CODE);
        assertEquals(1, byCode.path("total").asLong(), "q 命中耗材编号");
        JsonNode devices = getJson(admin, "/api/v1/ledger-entries", "assetType", "DEVICE");
        assertEquals(DEVICE_CODE + "", devices.path("items").get(0).path("device").path("assetNo").asText());
        JsonNode paged = getJson(admin, "/api/v1/ledger-entries", "size", "1");
        assertEquals(1, paged.path("items").size(), "size=1 只回一条");
        assertEquals(2, paged.path("total").asLong(), "本用例两条台账");
        assertEquals(2, paged.path("totalPages").asLong());
        assertEquals(422, getRaw(admin, "/api/v1/ledger-entries", "size", "101").getResponse().getStatus(),
                "size 超上限 422");
    }

    // ---- 夹具 ----

    private String keeperUsername() {
        return jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, keeperId);
    }

    private String displayNameOf(long userId) {
        return jdbc.queryForObject("SELECT display_name FROM sys_user WHERE id = ?", String.class, userId);
    }

    private long createModel() throws Exception {
        String body = "{\"code\":\"" + MODEL_CODE + "\",\"name\":\"S37 型号\",\"deviceCategoryId\":\"" + categoryId + "\"}";
        MvcResult result = write(admin, "/api/v1/device-models", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createDevice() throws Exception {
        String body = "{\"assetNo\":\"" + DEVICE_CODE + "\",\"name\":\"S37 设备\",\"deviceModelId\":\"" + modelId
                + "\",\"storageLocation\":\"S37 三楼库房\"}";
        MvcResult result = write(admin, "/api/v1/devices", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createConsumable() throws Exception {
        String body = "{\"code\":\"" + CONSUMABLE_CODE + "\",\"name\":\"S37 耗材\",\"specification\":\"S37 规格\","
                + "\"unit\":\"支\",\"consumableCategoryId\":\"" + consumableCategoryId + "\","
                + "\"warningThreshold\":0,\"status\":\"ENABLED\"}";
        MvcResult result = write(admin, "/api/v1/consumables", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long entryIdOf(String assetType, String code) throws Exception {
        JsonNode page = getJson(admin, "/api/v1/ledger-entries", "assetType", assetType, "q", code);
        assertEquals(1, page.path("total").asLong(), "登记时应自动建唯一台账：" + code);
        JsonNode item = page.path("items").get(0);
        return item.path("id").asLong();
    }

    private MvcResult write(Login who, String path, String body) throws Exception {
        return mvc.perform(post(path)
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult putJsonRaw(Login who, String path, String body) throws Exception {
        return mvc.perform(put(path)
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private JsonNode putJson(Login who, String path, String body, int expectedStatus) throws Exception {
        MvcResult result = putJsonRaw(who, path, body);
        assertEquals(expectedStatus, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private JsonNode getJson(Login who, String path, String... params) throws Exception {
        MvcResult result = getRaw(who, path, params);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private MvcResult getRaw(Login who, String path, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path).cookie(new Cookie(AuthCookies.SESSION, who.token));
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return mvc.perform(builder).andReturn();
    }

    private Login registerAs(String username, String role, Long lab) throws Exception {
        String created = authService.register(username, PASSWORD, "S37 账号", null).id();
        long id = Long.parseLong(created);
        jdbc.update("UPDATE sys_user SET role = ?, lab_id = ? WHERE id = ?", role, lab, id);
        Login login = login(username, PASSWORD);
        assertEquals(200, login.status);
        return new Login(login.status, login.token, login.csrf, id);
    }

    private Login login(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
        Cookie session = result.getResponse().getCookie(AuthCookies.SESSION);
        if (session == null || result.getResponse().getStatus() != 200) {
            return new Login(result.getResponse().getStatus(), null, null, 0);
        }
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        return new Login(200, session.getValue(), data.path("csrfToken").asText(), data.path("id").asLong());
    }

    private static String tail() {
        return UUID.randomUUID().toString().substring(0, 4);
    }

    private record Login(int status, String token, String csrf, long userId) {
    }
}