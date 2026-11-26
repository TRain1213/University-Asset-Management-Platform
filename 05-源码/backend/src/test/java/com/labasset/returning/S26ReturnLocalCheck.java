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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S26 按件归还登记核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的五件事：
 * <ul>
 *   <li>三件申请能一件一件登记，登记后设备**不释放**（借用仍有效、canBorrow 仍 false）；</li>
 *   <li>他人申请单的借用登记一律 404，角色不符 403；</li>
 *   <li>同一借用重复登记 409（不同幂等键），同键重放返回同一条且不新增；</li>
 *   <li>载荷与守卫：缺幂等键 400、缺 CSRF 403、字段越界 422、未知字段 422；</li>
 *   <li>实验室停用后仍可登记归还（归还属例外路径）。</li>
 * </ul>
 * 临时数据一律 `S26C-` / `s26check.` 前缀，结束按前缀清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S26ReturnLocalCheck {

    private static final String PREFIX = "s26check.";
    private static final String CODE = "S26C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S26Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long adminId;
    private Login admin;
    private long labId;
    private long categoryId;
    private long modelId;
    private final List<Long> devices = new ArrayList<>();
    private Login user;
    private long userId;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);

        String adminName = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(adminName, PASSWORD, "S26 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(adminName, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S26 测试型号', ?, 'S26 厂商', '规格 26', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");

        devices.clear();
        devices.add(createDevice(CODE + "D1"));
        devices.add(createDevice(CODE + "D2"));
        devices.add(createDevice(CODE + "D3"));

        user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        userId = userIdOf(user);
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
    void registerEachOfThreeDevicesSeparately() throws Exception {
        long applyId = submitAndLend();
        List<Long> borrowIds = borrowIdsOf(applyId);
        assertEquals(3, borrowIds.size());

        for (int i = 0; i < borrowIds.size(); i++) {
            MvcResult result = registerReturn(user, borrowIds.get(i), "第 " + (i + 1) + " 件轻微磕碰", null);
            assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
            JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
            assertEquals("PENDING", data.path("status").asText());
            assertEquals(String.valueOf(borrowIds.get(i)), data.path("borrowId").asText());
            assertEquals("S26 账号", data.path("registrant").path("name").asText());
            assertTrue(data.path("confirmer").isNull(), "登记后确认人必须显式 null");
            assertTrue(data.path("confirmedAt").isNull(), "登记后确认时刻必须显式 null");
        }

        // 登记不等于释放：三件借用仍有效，设备既不可借也不是「已归还」
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM asset_borrow WHERE device_apply_item_id IN "
                        + "(SELECT id FROM device_apply_item WHERE device_apply_id = ?) AND ended_at IS NOT NULL",
                Integer.class, applyId));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM device_return r JOIN asset_borrow b "
                + "ON b.id = r.borrow_id JOIN device_apply_item i ON i.id = b.device_apply_item_id "
                + "WHERE i.device_apply_id = ? AND r.status = 'PENDING'", Integer.class, applyId));
        for (Long deviceId : devices) {
            JsonNode device = getJson(admin, "/api/v1/devices/" + deviceId);
            assertEquals("RETURN_PENDING", device.path("displayStatus").asText());
            assertFalse(device.path("canBorrow").asBoolean(), "待确认归还时仍不可借");
            assertEquals("RETURN_PENDING", device.path("borrowState").asText());
        }
        // 申请单进度仍是「已借出」：登记不改变 returnedCount
        JsonNode apply = getJson(user, "/api/v1/device-applications/" + applyId);
        assertEquals("BORROWED", apply.path("progress").asText());
        assertEquals(0, apply.path("returnedCount").asInt());
        for (JsonNode item : apply.path("items")) {
            assertEquals("RETURN_PENDING", item.path("status").asText());
            assertTrue(item.path("returnId").isTextual(), "待确认归还的明细应带 returnId");
            assertFalse(item.path("returnId").asText().isBlank());
        }
        // 留痕三条
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_RETURN_REGISTERED' "
                + "AND actor_id = ?", Integer.class, userId));
    }

    @Test
    void othersBorrowAndWrongRoleRejected() throws Exception {
        long applyId = submitAndLend();
        long borrowId = borrowIdsOf(applyId).get(0);

        Login stranger = registerAs(PREFIX + "x" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        assertEquals(404, registerReturn(stranger, borrowId, "不是我借的", null).getResponse().getStatus(),
                "他人借用必须按不存在处理");
        assertEquals(403, registerReturn(admin, borrowId, "管理员代登记", null).getResponse().getStatus());
        assertEquals(403, registerReturn(sysAdmin(), borrowId, "系统管理员代登记", null).getResponse().getStatus());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM device_return r JOIN asset_borrow b "
                + "ON b.id = r.borrow_id JOIN asset_device d ON d.id = b.asset_device_id "
                + "WHERE d.asset_no LIKE ?", Integer.class, CODE + "%"));
    }

    @Test
    void duplicateAndIdempotentRegistration() throws Exception {
        long applyId = submitAndLend();
        long borrowId = borrowIdsOf(applyId).get(0);

        String key = UUID.randomUUID().toString();
        MvcResult first = registerReturn(user, borrowId, "外观完好", key);
        assertEquals(200, first.getResponse().getStatus(), first.getResponse().getContentAsString());
        String firstId = json.readTree(first.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult again = registerReturn(user, borrowId, "外观完好", null);
        assertEquals(409, again.getResponse().getStatus(), again.getResponse().getContentAsString());
        assertEquals("STATE_CONFLICT", json.readTree(again.getResponse().getContentAsString()).path("code").asText());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM device_return WHERE borrow_id = ?",
                Integer.class, borrowId));

        // 同键重放：返回同一条，不新增，带 Idempotent-Replayed
        MvcResult replay = registerReturn(user, borrowId, "外观完好", key);
        assertEquals(200, replay.getResponse().getStatus(), replay.getResponse().getContentAsString());
        assertEquals(firstId, json.readTree(replay.getResponse().getContentAsString()).path("data").path("id").asText());
        assertEquals("true", replay.getResponse().getHeader("Idempotent-Replayed"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM device_return WHERE borrow_id = ?",
                Integer.class, borrowId));

        // 缺幂等键 400、缺 CSRF 403
        assertEquals(400, mvc.perform(post("/api/v1/device-returns")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("X-CSRF-Token", user.csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(returnBody(borrowIdsOf(applyId).get(1), "缺幂等键")))
                .andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(post("/api/v1/device-returns")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(returnBody(borrowIdsOf(applyId).get(1), "缺 CSRF")))
                .andReturn().getResponse().getStatus());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM device_return r JOIN asset_borrow b "
                + "ON b.id = r.borrow_id JOIN asset_device d ON d.id = b.asset_device_id "
                + "WHERE d.asset_no LIKE ?", Integer.class, CODE + "%"), "缺键与缺 CSRF 的请求都不该留下归还行");
    }

    @Test
    void validationRejectsBadPayloads() throws Exception {
        long applyId = submitAndLend();
        long borrowId = borrowIdsOf(applyId).get(0);

        assertEquals(422, registerReturn(user, borrowId, "   ", null).getResponse().getStatus());
        assertEquals(422, registerReturn(user, borrowId, "字".repeat(501), null).getResponse().getStatus());
        assertEquals(422, registerReturn(user, 0L, "零", null).getResponse().getStatus());
        MvcResult unknown = mvc.perform(post("/api/v1/device-returns")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("X-CSRF-Token", user.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"borrowId\":\"" + borrowId + "\",\"conditionNote\":\"完好\",\"extra\":1}"))
                .andReturn();
        assertEquals(422, unknown.getResponse().getStatus(), unknown.getResponse().getContentAsString());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM device_return WHERE borrow_id = ?",
                Integer.class, borrowId));

        // 不存在的借用 → 404
        assertEquals(404, registerReturn(user, 987654321L, "完好", null).getResponse().getStatus());
    }

    @Test
    void returnStillAllowedWhenLabDisabled() throws Exception {
        long applyId = submitAndLend();
        long borrowId = borrowIdsOf(applyId).get(0);
        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        try {
            MvcResult result = registerReturn(user, borrowId, "实验室已停用仍可归还", null);
            assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
            JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
            assertEquals("PENDING", data.path("status").asText());
            // 设备仍未释放
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM asset_borrow WHERE id = ? AND ended_at IS NOT NULL",
                    Integer.class, borrowId));
        } finally {
            jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
        }
    }

    // ---- 辅助

    private long submitAndLend() throws Exception {
        String ids = devices.get(0) + "," + devices.get(1) + "," + devices.get(2);
        String body = "{\"deviceIds\":[\"" + ids.replace(",", "\",\"") + "\"],\"purpose\":\"S26 借出三件\","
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

        MvcResult reviewed = mvc.perform(post("/api/v1/device-applications/" + applyId + "/review")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVED\",\"opinion\":\"同意借出\"}"))
                .andReturn();
        assertEquals(200, reviewed.getResponse().getStatus(), reviewed.getResponse().getContentAsString());

        MvcResult lent = mvc.perform(post("/api/v1/device-applications/" + applyId + "/lend")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn();
        assertEquals(200, lent.getResponse().getStatus(), lent.getResponse().getContentAsString());
        return applyId;
    }

    private List<Long> borrowIdsOf(long applyId) {
        return jdbc.query("SELECT b.id FROM asset_borrow b JOIN device_apply_item i ON i.id = b.device_apply_item_id "
                        + "WHERE i.device_apply_id = ? ORDER BY b.asset_device_id",
                (rs, rowNum) -> rs.getLong(1), applyId);
    }

    private long createDevice(String assetNo) throws Exception {
        String body = "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + assetNo + " 设备\","
                + "\"deviceModelId\":\"" + modelId + "\",\"storageLocation\":\"S26 库位\"}";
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

    private MvcResult registerReturn(Login who, long borrowId, String note, String key) throws Exception {
        MockHttpServletRequestBuilder builder = post("/api/v1/device-returns")
                .header("Origin", ORIGIN)
                .cookie(new Cookie(AuthCookies.SESSION, who.token))
                .header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", key == null ? UUID.randomUUID().toString() : key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(returnBody(borrowId, note));
        return mvc.perform(builder).andReturn();
    }

    private static String returnBody(long borrowId, String note) {
        return "{\"borrowId\":\"" + borrowId + "\",\"conditionNote\":\"" + note.replace("\"", "'") + "\"}";
    }

    private JsonNode getJson(Login who, String path) throws Exception {
        MvcResult result = mvc.perform(get(path)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token)))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private Login sysAdmin() throws Exception {
        Login login = registerAs(PREFIX + "s" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        return login;
    }

    private long userIdOf(Login login) {
        return jdbc.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, login.username);
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S26 账号", null).id());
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
        return LocalDateTime.now(ZoneOffset.UTC).plusDays(7)
                .withNano(0).toString().replace(".000", "") + "Z";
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
