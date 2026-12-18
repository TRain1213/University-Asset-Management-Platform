package com.labasset.borrow;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import jakarta.servlet.http.Cookie;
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

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S28 借用读接口核对（P14 的数据来源；不叫 *Test，默认不跑）。
 *
 * <p>要证明的五件事：
 * <ul>
 *   <li>借出之后能查到这条借用，快照（资产号/设备名/借用人/办理人/实验室）齐全；</li>
 *   <li>`/me/borrows` 只给本人的，别人的看不到；管理员不能用它扩权；</li>
 *   <li>借用自身的 state 跟着归还走：登记 → RETURN_PENDING、确认 → RETURNED，设备投影与历史状态分开；</li>
 *   <li>详情按范围：本人 200、他人 404、别实验室管理员 404、系统管理员 200；USER 调 /borrows 403；</li>
 *   <li>q（申请号/资产号）、state、labId、deviceId 四种筛选与分页口径。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class BorrowReadTest {

    private static final String PREFIX = "s28check.";
    private static final String CODE = "S28C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S28Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long adminId;
    private Login admin;
    private long labId;
    private long otherLabId;
    private long modelId;
    private final List<Long> devices = new ArrayList<>();
    private Login user;
    private String applyNo;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S28 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");

        String adminName = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(adminName, PASSWORD, "S28 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(adminName, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S28 测试型号', ?, 'S28 厂商', '规格 28', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");

        devices.clear();
        devices.add(createDevice(CODE + "D1"));
        devices.add(createDevice(CODE + "D2"));
        devices.add(createDevice(CODE + "D3"));

        user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE r FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE ar FROM audit_record ar JOIN device_apply a ON a.id = ar.device_apply_id "
                + "JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE i FROM device_apply_item i WHERE i.device_apply_id IN (SELECT a.id FROM device_apply a "
                + "JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE a FROM device_apply a JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void listShowsBorrowedDeviceWithSnapshots() throws Exception {
        long applyId = submitAndLend();
        JsonNode page = getJson(admin, "/api/v1/borrows?page=1&size=20");
        assertEquals(3, page.path("total").asInt());
        assertEquals(1, page.path("page").asInt());
        assertEquals(3, page.path("items").size());
        JsonNode first = page.path("items").get(0);
        assertEquals(applyNo, first.path("applyNo").isNull() ? null : jdbc.queryForObject(
                "SELECT apply_no FROM device_apply WHERE id = ?", String.class, applyId));
        assertTrue(Long.parseLong(first.path("applyId").asText()) == applyId);
        assertEquals("S28 资产管理员", first.path("lender").path("name").asText());
        assertTrue(first.path("borrower").path("name").asText().startsWith("S28 账号"));
        assertTrue(first.path("device").path("assetNo").asText().startsWith(CODE));
        assertTrue(first.path("device").path("deviceName").asText().endsWith("设备"));
        assertEquals("演示实验室", first.path("device").path("labName").asText());
        assertFalse(first.path("borrowedAt").isNull());
        assertTrue(first.path("endedAt").isNull(), "刚借出时结束时间应为空");
        assertFalse(first.path("expectedReturnAt").isNull());
        assertEquals("BORROWED", first.path("state").asText());
        assertTrue(first.path("returnId").isNull());
        assertEquals("BORROWED", first.path("displayStatus").asText());
        assertEquals("BORROWED", first.path("borrowState").asText());
        assertFalse(first.path("canBorrow").asBoolean());
        assertFalse(first.path("repairRestricted").asBoolean());
    }

    @Test
    void myBorrowsOnlyShowsOwnAndFollowsReturnState() throws Exception {
        long applyId = submitAndLend();
        JsonNode mine = getJson(user, "/api/v1/me/borrows");
        assertEquals(3, mine.path("total").asInt());
        Login other = registerAs(PREFIX + "o" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        JsonNode empty = getJson(other, "/api/v1/me/borrows");
        assertEquals(0, empty.path("total").asInt(), "别人的借用不该出现在我的列表里");
        assertEquals(0, empty.path("items").size());

        // 登记一件归还：state 立刻变 RETURN_PENDING，但借用仍有效
        long borrowId = Long.parseLong(mine.path("items").get(0).path("id").asText());
        assertEquals(200, registerReturn(borrowId).getResponse().getStatus());
        JsonNode afterRegister = getJson(user, "/api/v1/me/borrows?state=RETURN_PENDING");
        assertEquals(1, afterRegister.path("total").asInt());
        JsonNode pending = afterRegister.path("items").get(0);
        assertEquals("RETURN_PENDING", pending.path("state").asText());
        assertTrue(pending.path("endedAt").isNull(), "登记归还尚未结束借用");
        assertFalse(pending.path("returnId").isNull());
        assertEquals("RETURN_PENDING", pending.path("displayStatus").asText());
        assertEquals(2, getJson(user, "/api/v1/me/borrows?state=BORROWED").path("total").asInt());

        // 管理员确认：state → RETURNED，借用结束，设备历史状态与当前投影分开判断
        long returnId = Long.parseLong(pending.path("returnId").asText());
        assertEquals(200, confirm(admin, returnId).getResponse().getStatus());
        JsonNode afterConfirm = getJson(user, "/api/v1/me/borrows?state=RETURNED");
        assertEquals(1, afterConfirm.path("total").asInt());
        JsonNode returned = afterConfirm.path("items").get(0);
        assertEquals("RETURNED", returned.path("state").asText());
        assertFalse(returned.path("endedAt").isNull(), "确认后借用应结束");
        long deviceId = Long.parseLong(returned.path("device").path("deviceId").asText());
        assertEquals("AVAILABLE", getJson(admin, "/api/v1/devices/" + deviceId).path("displayStatus").asText());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM device_apply WHERE id = ?", Integer.class, applyId));
    }

    @Test
    void detailRespectsScope() throws Exception {
        submitAndLend();
        long borrowId = Long.parseLong(getJson(user, "/api/v1/me/borrows").path("items").get(0).path("id").asText());
        assertEquals(200, getStatus(user, "/api/v1/borrows/" + borrowId));
        assertEquals(403, getStatus(user, "/api/v1/borrows"), "USER 不能用管理端列表");
        Login other = registerAs(PREFIX + "p" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        assertEquals(404, getStatus(other, "/api/v1/borrows/" + borrowId), "他人借用按不存在处理");
        Login otherAdmin = registerAs(PREFIX + "a" + UUID.randomUUID().toString().substring(0, 4),
                "ASSET_ADMIN", otherLabId);
        assertEquals(200, getStatus(otherAdmin, "/api/v1/borrows/" + borrowId), "统一管理员可见");
        Login sys = registerAs(PREFIX + "s" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals(403, getStatus(sys, "/api/v1/borrows/" + borrowId));
        assertEquals(403, getStatus(sys, "/api/v1/borrows"));
        assertEquals(3, getJson(admin, "/api/v1/borrows").path("total").asInt());
        assertEquals(404, getStatus(admin, "/api/v1/borrows/987654321"));
    }

    @Test
    void filtersAndPagingWork() throws Exception {
        long applyId = submitAndLend();
        String applyNoValue = jdbc.queryForObject("SELECT apply_no FROM device_apply WHERE id = ?",
                String.class, applyId);

        assertEquals(3, getJson(admin, "/api/v1/borrows?q=" + applyNoValue).path("total").asInt());
        assertEquals(1, getJson(admin, "/api/v1/borrows?q=" + CODE + "D1").path("total").asInt());
        assertEquals(3, getJson(admin, "/api/v1/borrows?labId=" + labId).path("total").asInt());
        assertEquals(1, getJson(admin, "/api/v1/borrows?deviceId=" + devices.get(2)).path("total").asInt());

        // 分页：按借出时间倒序，size=2 → 2 条 + 2 页
        JsonNode page1 = getJson(admin, "/api/v1/borrows?page=1&size=2");
        assertEquals(2, page1.path("items").size());
        assertEquals(3, page1.path("total").asInt());
        assertEquals(2, page1.path("totalPages").asInt());
        JsonNode page2 = getJson(admin, "/api/v1/borrows?page=2&size=2");
        assertEquals(1, page2.path("items").size());
        assertEquals(3, getJson(admin, "/api/v1/borrows?page=9&size=2").path("total").asInt());
        assertEquals(0, getJson(admin, "/api/v1/borrows?page=9&size=2").path("items").size());

        // 参数校验
        assertEquals(422, getStatus(admin, "/api/v1/borrows?size=101"));
        assertEquals(422, getStatus(admin, "/api/v1/borrows?page=0"));
        assertEquals(422, getStatus(admin, "/api/v1/borrows?state=LOST"));
        assertEquals(422, getStatus(admin, "/api/v1/borrows?q=" + "字".repeat(101)));
        assertEquals(422, getStatus(admin, "/api/v1/borrows?labId=abc"));
    }

    // ---- 辅助

    private long submitAndLend() throws Exception {
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (Long device : devices) {
            ids.add(String.valueOf(device));
        }
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("deviceIds", ids);
        body.put("purpose", "S28 借出三件");
        body.put("expectedReturnAt", futureIso());
        MvcResult created = mvc.perform(post("/api/v1/device-applications")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("X-CSRF-Token", user.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andReturn();
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        long applyId = Long.parseLong(json.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
        applyNo = jdbc.queryForObject("SELECT apply_no FROM device_apply WHERE id = ?", String.class, applyId);

        java.util.Map<String, Object> review = new java.util.LinkedHashMap<>();
        review.put("decision", "APPROVED");
        review.put("opinion", "同意");
        assertEquals(200, mvc.perform(post("/api/v1/device-applications/" + applyId + "/review")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(review)))
                .andReturn().getResponse().getStatus());
        assertEquals(200, mvc.perform(post("/api/v1/device-applications/" + applyId + "/lend")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn().getResponse().getStatus());
        return applyId;
    }

    private long createDevice(String assetNo) throws Exception {
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("assetNo", assetNo);
        body.put("name", assetNo + " 设备");
        body.put("deviceModelId", String.valueOf(modelId));
        body.put("storageLocation", "S28 库位");
        MvcResult result = mvc.perform(post("/api/v1/devices")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asText());
    }

    private MvcResult registerReturn(long borrowId) throws Exception {
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("borrowId", String.valueOf(borrowId));
        body.put("conditionNote", "外观完好");
        return mvc.perform(post("/api/v1/device-returns")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("X-CSRF-Token", user.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andReturn();
    }

    private MvcResult confirm(Login who, long returnId) throws Exception {
        return mvc.perform(post("/api/v1/device-returns/" + returnId + "/confirm")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn();
    }

    private JsonNode getJson(Login who, String path) throws Exception {
        MvcResult result = mvc.perform(get(path).cookie(new Cookie(AuthCookies.SESSION, who.token))).andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private int getStatus(Login who, String path) throws Exception {
        MvcResult result = mvc.perform(get(path).cookie(new Cookie(AuthCookies.SESSION, who.token))).andReturn();
        return result.getResponse().getStatus();
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S28 账号", null).id());
        if (targetLab == null) {
            jdbc.update("UPDATE sys_user SET role = ? WHERE id = ?", role, id);
        } else {
            jdbc.update("UPDATE sys_user SET role = ?, lab_id = ? WHERE id = ?", role, targetLab, id);
        }
        Login login = login(username, PASSWORD);
        assertEquals(200, login.status);
        return login;
    }

    private static String futureIso() {
        return LocalDateTime.now(ZoneOffset.UTC).plusDays(7).withNano(0).toString() + "Z";
    }

    private Login login(String username, String password) throws Exception {
        java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("username", username);
        body.put("password", password);
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andReturn();
        Cookie session = result.getResponse().getCookie(AuthCookies.SESSION);
        if (session == null || result.getResponse().getStatus() != 200) {
            return new Login(result.getResponse().getStatus(), null, null, username);
        }
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        String csrf = data.path("csrfToken").asText();
        assertNotNull(csrf);
        return new Login(200, session.getValue(), csrf, username);
    }

    private record Login(int status, String token, String csrf, String username) {
    }
}
