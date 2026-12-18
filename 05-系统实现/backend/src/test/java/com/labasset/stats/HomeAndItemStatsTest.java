package com.labasset.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import jakarta.servlet.http.Cookie;
import java.time.ZoneOffset;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S40 本机真库核对：首页汇总（API-089）与按品目领用统计（API-091）。
 *
 * <p>类名故意不以 {@code Test} 结尾；显式执行：
 * {@code mvn -B test -Dtest=HomeAndItemStatsTest -Dsurefire.failIfNoSpecifiedTests=false}。
 *
 * <p>对应施工单自检：设备与耗材口径分开、统计数字可下钻、单位不混加。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class HomeAndItemStatsTest {

    private static final String PREFIX = "s40check.";
    private static final String CODE = "S40C-";
    private static final String MODEL = "S40C-M1";
    private static final String LAB2 = "S40C-LAB2";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S40Passw0rd!1";
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long labId;
    private long lab2;
    private long categoryId;
    private long consumableCategoryId;
    private long modelId;
    private Login admin;
    private Login user;
    private Login sys;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        consumableCategoryId = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = 'DEMO-CON-CAT-01'", Long.class);

        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, ?, 1)", LAB2, "S40 第二实验室");
        lab2 = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, LAB2);

        admin = registerAs(PREFIX + "admin" + tail(), "ASSET_ADMIN", labId);
        user = registerAs(PREFIX + "user" + tail(), "USER", labId);
        sys = registerAs(PREFIX + "sys" + tail(), "SYSTEM_ADMIN", null);

        modelId = createModel();
        createDevice("A1", admin);
        createDevice("A2", admin);
        // 另一间实验室的设备：资产管理员只能在自己的 lab 建，这里直接落一行
        jdbc.update("INSERT INTO asset_device (asset_no, name, lab_id, device_model_id, location, created_by) "
                + "VALUES (?, 'S40 设备 B1', ?, ?, 'S40 四楼', ?)", CODE + "B1", lab2, modelId, sys.userId);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE sr FROM stock_record sr JOIN consumable c ON c.id = sr.consumable_id WHERE c.item_code LIKE 'S40C-%'");
        jdbc.update("DELETE i FROM stock_issue_order_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE 'S40C-%'");
        jdbc.update("DELETE o FROM stock_issue_order o WHERE o.issued_by IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE ai FROM consumable_apply_item ai JOIN consumable_apply a ON a.id = ai.consumable_apply_id "
                + "WHERE a.apply_no LIKE 'CA-%' AND a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE au FROM audit_record au JOIN consumable_apply a ON a.id = au.consumable_apply_id "
                + "WHERE a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE a FROM consumable_apply a WHERE a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE ae FROM stock_record ae JOIN consumable c2 ON c2.id = ae.consumable_id WHERE c2.item_code LIKE 'S40C-%'");
        jdbc.update("DELETE ii FROM stock_in_order_item ii JOIN consumable c ON c.id = ii.consumable_id WHERE c.item_code LIKE 'S40C-%'");
        jdbc.update("DELETE o FROM stock_in_order o WHERE o.posted_by IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN device_apply a ON a.id = i.device_apply_id "
                + "WHERE a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE au FROM audit_record au JOIN device_apply a ON a.id = au.device_apply_id "
                + "WHERE a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE a FROM device_apply a WHERE a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id WHERE d.asset_no LIKE 'S40C-%'");
        jdbc.update("DELETE l FROM ledger_entry l JOIN consumable c ON c.id = l.consumable_id WHERE c.item_code LIKE 'S40C-%'");
        jdbc.update("DELETE l FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE 'S40C-%'");
        jdbc.update("DELETE FROM consumable WHERE item_code LIKE 'S40C-%'");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE 'S40C-%'");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code = ?", MODEL);
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code = ?", LAB2);
    }

    @Test
    void homeCountsFollowRoleScope() throws Exception {
        // 本 lab 一件预警品目（库存 1 < 阈值 5），另一间实验室一件正常品目
        long warnId = newConsumable("W1", "S40 预警品目", 5);
        inbound(warnId, 1);
        long okId = newConsumable("O1", "S40 正常品目", 3);
        inbound(okId, 9);

        // 待审：USER 的两张申请（设备 + 耗材各一）
        createDeviceApply();
        long conApply = createConsumableApply(warnId, 2);

        JsonNode userHome = getJson(user, "/api/v1/stats/home");
        assertEquals("PUBLIC_AND_OWN", userHome.path("scope").asText());
        assertEquals(1, userHome.path("myPendingDeviceApplications").asLong(), "本人待审设备申请 1 条");
        assertEquals(1, userHome.path("myPendingConsumableApplications").asLong(), "本人待审耗材申请 1 条");
        assertEquals(1, userHome.path("warningItemCount").asLong(), "预警按品目条数：只有那件低于阈值的");
        assertEquals(3, userHome.path("deviceCount").asLong(), "USER 看到的是启用实验室的设备目录（三台）");

        JsonNode adminHome = getJson(admin, "/api/v1/stats/home");
        assertEquals("ALL", adminHome.path("scope").asText());
        assertEquals(3, adminHome.path("deviceCount").asLong(), "统一管理员全校共 3 台");
        assertEquals(1, adminHome.path("warningItemCount").asLong());
        assertEquals(1, adminHome.path("myPendingDeviceApplications").asLong(), "待审设备申请");

        JsonNode sysHome = getJson(sys, "/api/v1/stats/home");
        assertEquals("ALL", sysHome.path("scope").asText());
        assertEquals(3, sysHome.path("deviceCount").asLong());

        assertTrue(conApply > 0);
    }

    @Test
    void itemStatsSumIssuedWithinRangeAndKeepUnitsApart() throws Exception {
        long pen = newConsumable("P1", "S40 签字笔", 0, "支");
        long box = newConsumable("B1", "S40 订书钉", 0, "盒");
        inbound(pen, 20);
        inbound(box, 15);
        issue(pen, 7);
        issue(box, 3);

        String from = LocalDateTime.now(ZoneOffset.UTC).minusHours(2).format(ISO);
        String to = LocalDateTime.now(ZoneOffset.UTC).plusHours(2).format(ISO);
        JsonNode stats = getJson(admin, "/api/v1/stats/items", "startAt", from, "endAt", to);
        assertEquals(2, stats.path("rows").size(), "两个品目两行，单位不同不合并");

        JsonNode penRow = rowOf(stats, pen);
        assertEquals(7, penRow.path("issuedQuantity").asLong(), "issuedQuantity 是数量之和");
        assertEquals(1, penRow.path("detailRowCount").asLong(), "明细条数单独给");
        assertEquals("支", penRow.path("unit").asText());
        assertEquals(13, penRow.path("currentStock").asLong(), "当前库存是发放后的余额");
        assertEquals("/api/v1/issue-items", penRow.path("drilldownPath").asText());

        JsonNode boxRow = rowOf(stats, box);
        assertEquals(3, boxRow.path("issuedQuantity").asLong());
        assertEquals("盒", boxRow.path("unit").asText());

        String code = jdbc.queryForObject("SELECT item_code FROM consumable WHERE id = ?", String.class, pen);
        assertEquals(code, penRow.path("itemCode").asText());
        JsonNode exact = getJson(admin, "/api/v1/stats/items", "startAt", from, "endAt", to, "itemCode", code);
        assertEquals(1, exact.path("rows").size());
        assertEquals(7, rowOf(exact, pen).path("issuedQuantity").asLong());
        JsonNode prefix = getJson(admin, "/api/v1/stats/items", "startAt", from, "endAt", to, "itemCode", "S40C-");
        assertEquals(0, prefix.path("rows").size());

        // 区间外没有发放
        String oldFrom = LocalDateTime.now(ZoneOffset.UTC).minusDays(10).format(ISO);
        String oldTo = LocalDateTime.now(ZoneOffset.UTC).minusDays(9).format(ISO);
        JsonNode empty = getJson(admin, "/api/v1/stats/items", "startAt", oldFrom, "endAt", oldTo);
        assertEquals(0, empty.path("rows").size(), "上周没有发放就是空，不拿申请充数");
    }

    @Test
    void rangeAndRoleValidation() throws Exception {
        String from = LocalDateTime.now(ZoneOffset.UTC).minusHours(1).format(ISO);
        String to = LocalDateTime.now(ZoneOffset.UTC).plusHours(1).format(ISO);
        assertEquals(422, getRaw(admin, "/api/v1/stats/items", "startAt", from).getResponse().getStatus(),
                "缺 endAt 是参数错误");
        assertEquals(422, getRaw(admin, "/api/v1/stats/items", "startAt", to, "endAt", from).getResponse().getStatus(),
                "startAt 必须早于 endAt");
        assertEquals(403, getRaw(user, "/api/v1/stats/items", "startAt", from, "endAt", to).getResponse().getStatus(),
                "使用人员没有领用统计");

        // 首页三种角色都能看
        assertEquals(200, getRaw(user, "/api/v1/stats/home").getResponse().getStatus());
        assertEquals(200, getRaw(admin, "/api/v1/stats/home").getResponse().getStatus());
        assertEquals(200, getRaw(sys, "/api/v1/stats/home").getResponse().getStatus());
    }

    // ---- 夹具 ----

    private JsonNode rowOf(JsonNode stats, long consumableId) {
        for (JsonNode row : stats.path("rows")) {
            if (row.path("consumableId").asLong() == consumableId) {
                return row;
            }
        }
        throw new AssertionError("统计里没有品目 " + consumableId);
    }

    private long createModel() throws Exception {
        String body = "{\"code\":\"" + MODEL + "\",\"name\":\"S40 型号\",\"deviceCategoryId\":\"" + categoryId + "\"}";
        MvcResult result = write(admin, "/api/v1/device-models", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private void createDevice(String suffix, Login actor) throws Exception {
        String assetNo = CODE + suffix;
        String body = "{\"assetNo\":\"" + assetNo + "\",\"name\":\"S40 设备 " + suffix + "\",\"deviceModelId\":\"" + modelId + "\"}";
        MvcResult result = write(actor, "/api/v1/devices", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private long newConsumable(String suffix, String name, long threshold) throws Exception {
        return newConsumable(suffix, name, threshold, "支");
    }

    private long newConsumable(String suffix, String name, long threshold, String unit) throws Exception {
        String body = "{\"code\":\"" + CODE + suffix + "\",\"name\":\"" + name + "\",\"specification\":\"S40 规格\","
                + "\"unit\":\"" + unit + "\",\"consumableCategoryId\":\"" + consumableCategoryId + "\","
                + "\"warningThreshold\":" + threshold + ",\"status\":\"ENABLED\"}";
        MvcResult result = write(admin, "/api/v1/consumables", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private void inbound(long consumableId, long quantity) throws Exception {
        String body = "{\"source\":\"S40 采购\",\"items\":[{\"consumableId\":\"" + consumableId
                + "\",\"quantity\":" + quantity + "}]}";
        MvcResult result = write(admin, "/api/v1/inbound-orders", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private long createConsumableApply(long consumableId, long quantity) throws Exception {
        String body = "{\"consumableId\":\"" + consumableId + "\",\"quantity\":" + quantity + ",\"purpose\":\"S40 统计夹具\"}";
        MvcResult result = write(user, "/api/v1/consumable-applications", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private void createDeviceApply() throws Exception {
        long deviceId = jdbc.queryForObject("SELECT id FROM asset_device WHERE asset_no = ?", Long.class, CODE + "A1");
        String body = "{\"deviceIds\":[\"" + deviceId + "\"],\"purpose\":\"S40 统计夹具\","
                + "\"expectedReturnAt\":\"" + LocalDateTime.now(ZoneOffset.UTC).plusDays(3).format(ISO) + "\"}";
        MvcResult result = write(user, "/api/v1/device-applications", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    /** 走真实链路：申请 → 审核通过 → 发放，拿到真实发放单与流水。 */
    private void issue(long consumableId, long quantity) throws Exception {
        long applyId = createConsumableApply(consumableId, quantity);
        MvcResult reviewed = write(admin, "/api/v1/consumable-applications/" + applyId + "/review",
                "{\"decision\":\"APPROVED\",\"opinion\":\"S40 审核通过\"}");
        assertEquals(200, reviewed.getResponse().getStatus(), reviewed.getResponse().getContentAsString());
        MvcResult issued = write(admin, "/api/v1/consumable-applications/" + applyId + "/issue", "{}");
        assertEquals(200, issued.getResponse().getStatus(), issued.getResponse().getContentAsString());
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
        long id = Long.parseLong(authService.register(username, PASSWORD, "S40 账号", null).id());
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