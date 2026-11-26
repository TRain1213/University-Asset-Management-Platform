package com.labasset.returning;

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
 * S27 归还确认与进度汇总核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的五件事：
 * <ul>
 *   <li>确认一件后其余两件仍是「未还」、进度显示部分归还（PARTIALLY_RETURNED），全确认后 RETURNED；</li>
 *   <li>确认会写 `asset_borrow.ended_at` 真正释放设备，设备回到 AVAILABLE 且可借；</li>
 *   <li>同一件重复确认不新增记录（不同键 409、同键重放 200 同一条）；</li>
 *   <li>角色与范围：USER/系统管理员 403，别实验室 404；</li>
 *   <li>实验室停用后仍可确认（历史收尾例外）。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S27ReturnConfirmLocalCheck {

    private static final String PREFIX = "s27check.";
    private static final String CODE = "S27C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S27Passw0rd!1";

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

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S27 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");

        String adminName = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(adminName, PASSWORD, "S27 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(adminName, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S27 测试型号', ?, 'S27 厂商', '规格 27', 1, ?)", CODE + "MODEL1", categoryId, adminId);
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
    void confirmOneByOneUpdatesProgressAndReleasesDevice() throws Exception {
        long applyId = submitAndLend();
        List<Long> borrowIds = borrowIdsOf(applyId);
        for (Long borrowId : borrowIds) {
            assertEquals(200, registerReturn(borrowId).getResponse().getStatus());
        }
        List<Long> returnIds = returnIdsOf(applyId);
        assertEquals(3, returnIds.size());

        // 确认第一件
        MvcResult first = confirm(admin, returnIds.get(0), "完好");
        assertEquals(200, first.getResponse().getStatus(), first.getResponse().getContentAsString());
        JsonNode data = json.readTree(first.getResponse().getContentAsString()).path("data");
        assertEquals("CONFIRMED", data.path("status").asText());
        assertEquals("S27 资产管理员", data.path("confirmer").path("name").asText());
        assertFalse(data.path("confirmedAt").isNull());

        JsonNode apply = getJson(admin, "/api/v1/device-applications/" + applyId);
        assertEquals("PARTIALLY_RETURNED", apply.path("progress").asText());
        assertEquals(1, apply.path("returnedCount").asInt());
        assertEquals(3, apply.path("itemCount").asInt());

        long releasedId = deviceIdOfBorrow(returnIds.get(0));
        JsonNode released = getJson(admin, "/api/v1/devices/" + releasedId);
        assertEquals("AVAILABLE", released.path("displayStatus").asText());
        assertTrue(released.path("canBorrow").asBoolean(), "确认后设备应恢复可借");
        for (int i = 1; i < returnIds.size(); i++) {
            long otherDevice = deviceIdOfBorrow(returnIds.get(i));
            JsonNode pending = getJson(admin, "/api/v1/devices/" + otherDevice);
            assertEquals("RETURN_PENDING", pending.path("displayStatus").asText(), "其余两件仍在待确认");
        }

        // 确认剩下两件 → 全部归还
        for (int i = 1; i < returnIds.size(); i++) {
            assertEquals(200, confirm(admin, returnIds.get(i), "完好").getResponse().getStatus());
        }
        JsonNode done = getJson(user, "/api/v1/device-applications/" + applyId);
        assertEquals("RETURNED", done.path("progress").asText());
        assertEquals(3, done.path("returnedCount").asInt());
        for (JsonNode item : done.path("items")) {
            assertEquals("RETURNED", item.path("status").asText());
        }
        // 每件借用都已结束，且结束时刻不早于提交时刻
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM asset_borrow b JOIN device_apply_item i "
                + "ON i.id = b.device_apply_item_id WHERE i.device_apply_id = ? AND b.ended_at IS NOT NULL",
                Integer.class, applyId));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM device_return r JOIN asset_borrow b "
                + "ON b.id = r.borrow_id JOIN device_apply_item i ON i.id = b.device_apply_item_id "
                + "WHERE i.device_apply_id = ? AND r.confirmed_at >= r.submitted_at", Integer.class, applyId));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_RETURN_CONFIRMED' "
                + "AND actor_id = ?", Integer.class, adminId));
    }

    @Test
    void doubleConfirmDoesNotAddRecords() throws Exception {
        long applyId = submitAndLend();
        long borrowId = borrowIdsOf(applyId).get(0);
        long returnId = json.readTree(registerReturn(borrowId).getResponse().getContentAsString())
                .path("data").path("id").asLong();

        String key = UUID.randomUUID().toString();
        MvcResult first = confirm(admin, returnId, "完好", key);
        assertEquals(200, first.getResponse().getStatus(), first.getResponse().getContentAsString());

        MvcResult again = confirm(admin, returnId, "完好", null);
        assertEquals(409, again.getResponse().getStatus(), again.getResponse().getContentAsString());
        assertEquals("STATE_CONFLICT", json.readTree(again.getResponse().getContentAsString()).path("code").asText());

        MvcResult replay = confirm(admin, returnId, "完好", key);
        assertEquals(200, replay.getResponse().getStatus(), replay.getResponse().getContentAsString());
        assertEquals("true", replay.getResponse().getHeader("Idempotent-Replayed"));

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM device_return WHERE borrow_id = ?",
                Integer.class, borrowId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM device_return WHERE borrow_id = ? AND status = 'CONFIRMED'",
                Integer.class, borrowId));
    }

    @Test
    void roleAndScopeGuards() throws Exception {
        long applyId = submitAndLend();
        long returnId = json.readTree(registerReturn(borrowIdsOf(applyId).get(0)).getResponse().getContentAsString())
                .path("data").path("id").asLong();

        assertEquals(403, confirm(user, returnId, "本人确认").getResponse().getStatus());
        Login sys = registerAs(PREFIX + "s" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals(403, confirm(sys, returnId, "系统管理员确认").getResponse().getStatus());

        Login otherAdmin = registerAs(PREFIX + "a" + UUID.randomUUID().toString().substring(0, 4),
                "ASSET_ADMIN", otherLabId);
        assertEquals(404, confirm(otherAdmin, returnId, "别实验室确认").getResponse().getStatus());

        assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM device_return WHERE id = ?",
                String.class, returnId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM asset_borrow b JOIN device_return r "
                + "ON r.borrow_id = b.id WHERE r.id = ? AND b.ended_at IS NOT NULL", Integer.class, returnId));
    }

    @Test
    void confirmStillAllowedWhenLabDisabled() throws Exception {
        long applyId = submitAndLend();
        long returnId = json.readTree(registerReturn(borrowIdsOf(applyId).get(0)).getResponse().getContentAsString())
                .path("data").path("id").asLong();
        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        try {
            MvcResult result = confirm(admin, returnId, "停用后收尾");
            assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
            assertEquals("CONFIRMED", json.readTree(result.getResponse().getContentAsString())
                    .path("data").path("status").asText());
        } finally {
            jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
        }
    }

    @Test
    void confirmRejectsBadPayloadAndUnknownReturn() throws Exception {
        long applyId = submitAndLend();
        long returnId = json.readTree(registerReturn(borrowIdsOf(applyId).get(0)).getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MvcResult tooLong = confirm(admin, returnId, "字".repeat(501));
        assertEquals(422, tooLong.getResponse().getStatus(), tooLong.getResponse().getContentAsString());
        assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM device_return WHERE id = ?",
                String.class, returnId));
        assertEquals(404, confirm(admin, 987654321L, "不存在").getResponse().getStatus());
        // 不带请求体也能确认（ActionNote 允许 {}）
        assertEquals(200, confirm(admin, returnId, null).getResponse().getStatus());
    }

    // ---- 辅助

    private long submitAndLend() throws Exception {
        StringBuilder ids = new StringBuilder();
        for (Long device : devices) {
            if (ids.length() > 0) {
                ids.append("\",\"");
            }
            ids.append(device);
        }
        String body = "{\"deviceIds\":[\"" + ids + "\"],\"purpose\":\"S27 借出三件\","
                + "\"expectedReturnAt\":\"" + futureIso() + "\"}";
        MvcResult created = mvc.perform(post("/api/v1/device-applications")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("X-CSRF-Token", user.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        long applyId = Long.parseLong(json.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());
        assertEquals(200, mvc.perform(post("/api/v1/device-applications/" + applyId + "/review")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"opinion\":\"同意\"}"))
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

    private List<Long> borrowIdsOf(long applyId) {
        return jdbc.query("SELECT b.id FROM asset_borrow b JOIN device_apply_item i ON i.id = b.device_apply_item_id "
                        + "WHERE i.device_apply_id = ? ORDER BY b.asset_device_id",
                (rs, rowNum) -> rs.getLong(1), applyId);
    }

    private List<Long> returnIdsOf(long applyId) {
        return jdbc.query("SELECT r.id FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                        + "JOIN device_apply_item i ON i.id = b.device_apply_item_id "
                        + "WHERE i.device_apply_id = ? ORDER BY r.id",
                (rs, rowNum) -> rs.getLong(1), applyId);
    }

    private long deviceIdOfBorrow(long returnId) {
        return jdbc.queryForObject("SELECT b.asset_device_id FROM device_return r JOIN asset_borrow b "
                + "ON b.id = r.borrow_id WHERE r.id = ?", Long.class, returnId);
    }

    private long createDevice(String assetNo) throws Exception {
        String body = "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + assetNo + " 设备\","
                + "\"deviceModelId\":\"" + modelId + "\",\"storageLocation\":\"S27 库位\"}";
        MvcResult result = mvc.perform(post("/api/v1/devices")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asText());
    }

    private MvcResult registerReturn(long borrowId) throws Exception {
        return mvc.perform(post("/api/v1/device-returns")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("X-CSRF-Token", user.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"borrowId\":\"" + borrowId + "\",\"conditionNote\":\"外观完好\"}"))
                .andReturn();
    }

    private MvcResult confirm(Login who, long returnId, String remark) throws Exception {
        return confirm(who, returnId, remark, null);
    }

    private MvcResult confirm(Login who, long returnId, String remark, String key) throws Exception {
        String body = remark == null ? "{}" : "{\"remark\":\"" + remark.replace("\"", "'") + "\"}";
        MockHttpServletRequestBuilder builder = post("/api/v1/device-returns/" + returnId + "/confirm")
                .header("Origin", ORIGIN)
                .cookie(new Cookie(AuthCookies.SESSION, who.token))
                .header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", key == null ? UUID.randomUUID().toString() : key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        return mvc.perform(builder).andReturn();
    }

    private JsonNode getJson(Login who, String path) throws Exception {
        MvcResult result = mvc.perform(get(path)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token)))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S27 账号", null).id());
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
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
        Cookie session = result.getResponse().getCookie(AuthCookies.SESSION);
        if (session == null || result.getResponse().getStatus() != 200) {
            return new Login(result.getResponse().getStatus(), null, null, username);
        }
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        String csrf = data.path("csrfToken").asText();
        assertNotNull(csrf);
        assertFalse(csrf.isBlank());
        return new Login(200, session.getValue(), csrf, username);
    }

    private record Login(int status, String token, String csrf, String username) {
    }
}
