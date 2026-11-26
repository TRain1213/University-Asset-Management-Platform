package com.labasset.repair;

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
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S30 维修记录与维修限制核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的六件事：
 * <ul>
 *   <li>REPORTED→PROCESSING→COMPLETED 的迁移；只有 PROCESSING 才能登记结果；</li>
 *   <li>REPAIRED 才清 `restrict_flag`（设备回到可借），UNREPAIRED 保持受限且**本期不可再报修**；</li>
 *   <li>结果唯一：同单第二条结果 409（并发也只成一条）；</li>
 *   <li>解除限制**不抹掉有效借用**：借出中报修 → 修好 → 借用仍在；</li>
 *   <li>实验室停用后仍可处理与完结；</li>
 *   <li>范围：USER/系统管理员不能处理，别实验室管理员 404，USER 只看自己报修的维修记录。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S30RepairProcessLocalCheck {

    private static final String PREFIX = "s30check.";
    private static final String CODE = "S30C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S30Passw0rd!1";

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
    private Login otherUser;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S30 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");

        String adminName = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(adminName, PASSWORD, "S30 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(adminName, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S30 测试型号', ?, 'S30 厂商', '规格 30', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");

        devices.clear();
        devices.add(createDevice(CODE + "D1"));
        devices.add(createDevice(CODE + "D2"));
        devices.add(createDevice(CODE + "D3"));

        user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        otherUser = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE rr FROM device_repair_record rr JOIN device_repair_report r ON r.id = rr.repair_report_id "
                + "JOIN asset_device d ON d.id = r.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE r FROM device_repair_report r JOIN asset_device d ON d.id = r.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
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
    void repairedClearsRestrictionAndRecordsResult() throws Exception {
        long deviceId = devices.get(0);
        long reportId = report(user, deviceId, "风扇异响");
        assertEquals(1, restrictFlag(deviceId));

        MvcResult processed = process(admin, reportId, "已拆机检查");
        assertEquals(200, processed.getResponse().getStatus(), processed.getResponse().getContentAsString());
        JsonNode afterProcess = json.readTree(processed.getResponse().getContentAsString()).path("data");
        assertEquals("PROCESSING", afterProcess.path("status").asText());
        assertEquals("已拆机检查", afterProcess.path("processRemark").asText());
        assertTrue(!afterProcess.path("processingAt").isNull());
        assertEquals(1, restrictFlag(deviceId), "处理中限制不变");

        MvcResult result = finalize(admin, reportId, "REPAIRED", "12.50");
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode done = json.readTree(result.getResponse().getContentAsString()).path("data");
        assertEquals("COMPLETED", done.path("status").asText());
        assertTrue(!done.path("completedAt").isNull());
        JsonNode record = done.path("finalRecord");
        assertEquals("REPAIRED", record.path("result").asText());
        assertEquals("12.50", record.path("cost").asText());
        assertEquals("S30 外修师傅", record.path("repairerName").asText());
        assertEquals(admin.username, jdbc.queryForObject(
                "SELECT u.username FROM device_repair_record rr JOIN sys_user u ON u.id = rr.handled_by "
                        + "WHERE rr.repair_report_id = ?", String.class, reportId));

        assertEquals(0, restrictFlag(deviceId), "REPAIRED 必须清限制");
        JsonNode device = getJson(admin, "/api/v1/devices/" + deviceId);
        assertEquals("AVAILABLE", device.path("displayStatus").asText());
        assertEquals(true, device.path("canBorrow").asBoolean());

        JsonNode records = getJson(admin, "/api/v1/repair-records?q=" + done.path("reportNo").asText());
        assertEquals(1, records.path("total").asInt());
        assertEquals("REPAIRED", records.path("items").get(0).path("result").asText());
    }

    @Test
    void unrepairedKeepsRestrictionAndBlocksRereport() throws Exception {
        long deviceId = devices.get(1);
        long reportId = report(user, deviceId, "主板烧毁");
        assertEquals(200, process(admin, reportId, "送修").getResponse().getStatus());
        assertEquals(200, finalize(admin, reportId, "UNREPAIRED", "0.00").getResponse().getStatus());

        assertEquals(1, restrictFlag(deviceId), "UNREPAIRED 必须保持限制");
        JsonNode device = getJson(admin, "/api/v1/devices/" + deviceId);
        assertEquals("REPAIRING", device.path("displayStatus").asText());
        assertEquals(false, device.path("canBorrow").asBoolean());

        MvcResult again = reportRaw(user, deviceId, "再报一次");
        assertEquals(409, again.getResponse().getStatus());
        assertEquals("UNREPAIRED_LOCKED", json.readTree(again.getResponse().getContentAsString()).path("code").asText());
    }

    @Test
    void resultRequiresProcessingAndIsUnique() throws Exception {
        long deviceId = devices.get(2);
        long reportId = report(user, deviceId, "屏幕闪烁");
        // 未处理直接登记结果 → 409
        MvcResult early = finalize(admin, reportId, "REPAIRED", "1.00");
        assertEquals(409, early.getResponse().getStatus());
        assertEquals("STATE_CONFLICT", json.readTree(early.getResponse().getContentAsString()).path("code").asText());

        assertEquals(200, process(admin, reportId, "检修中").getResponse().getStatus());
        // 同一单重复处理 → 409
        assertEquals(409, process(admin, reportId, "再处理一次").getResponse().getStatus());
        assertEquals(200, finalize(admin, reportId, "REPAIRED", "1.00").getResponse().getStatus());
        // 第二条结果 → 409
        assertEquals(409, finalize(admin, reportId, "UNREPAIRED", "2.00").getResponse().getStatus());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM device_repair_record WHERE repair_report_id = ?", Integer.class, reportId));
        assertEquals(0, restrictFlag(deviceId), "第一条结果（REPAIRED）已清限制，第二条被拒不得改动");
    }

    @Test
    void repairedDoesNotEraseActiveBorrow() throws Exception {
        long applyId = submitAndLend(List.of(devices.get(0)));
        long borrowId = borrowIdsOf(applyId).get(0);
        long deviceId = devices.get(0);
        long reportId = report(user, deviceId, "借出中摔裂");
        assertEquals(200, process(admin, reportId, "换外壳").getResponse().getStatus());
        assertEquals(200, finalize(admin, reportId, "REPAIRED", "60.00").getResponse().getStatus());

        // 借用仍在
        assertNull(jdbc.queryForObject("SELECT ended_at FROM asset_borrow WHERE id = ?", LocalDateTime.class, borrowId));
        JsonNode device = getJson(admin, "/api/v1/devices/" + deviceId);
        assertEquals("BORROWED", device.path("displayStatus").asText(), "修好只解维修限制，借用仍占着设备");
        assertEquals(false, device.path("canBorrow").asBoolean());

        // 确认归还 → 设备回 AVAILABLE
        long returnId = Long.parseLong(json.readTree(registerReturn(user, borrowId)
                .getResponse().getContentAsString()).path("data").path("id").asText());
        assertEquals(200, mvc.perform(post("/api/v1/device-returns/" + returnId + "/confirm")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andReturn().getResponse().getStatus());
        assertEquals("AVAILABLE", getJson(admin, "/api/v1/devices/" + deviceId).path("displayStatus").asText());
    }

    @Test
    void labDisabledStillAllowsProcessingAndFinalize() throws Exception {
        long deviceId = devices.get(1);
        long reportId = report(user, deviceId, "实验室停用后报的修");
        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        try {
            assertEquals(200, process(admin, reportId, "停用期间照修").getResponse().getStatus());
            assertEquals(200, finalize(admin, reportId, "REPAIRED", "0.00").getResponse().getStatus());
            assertEquals(0, restrictFlag(deviceId));
        } finally {
            jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
        }
    }

    @Test
    void rolesAndScopeFollowContract() throws Exception {
        long mine = report(user, devices.get(0), "我的报修");
        long others = report(otherUser, devices.get(1), "别人的报修");

        // 写只给 ASSET_ADMIN
        assertEquals(403, process(user, mine, "用户想自己处理").getResponse().getStatus());
        assertEquals(403, process(otherUser, others, "另一个用户").getResponse().getStatus());
        Login system = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals(403, process(system, mine, "系统管理员").getResponse().getStatus());

        // 别实验室管理员 404
        Login otherAdmin = registerAs(PREFIX + "a" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLabId);
        assertEquals(404, process(otherAdmin, mine, "别 lab 处理").getResponse().getStatus());
        assertEquals(404, finalize(otherAdmin, mine, "REPAIRED", "0.00").getResponse().getStatus());

        // 走完一单后：USER 只看自己报修的维修记录
        assertEquals(200, process(admin, mine, "处理").getResponse().getStatus());
        assertEquals(200, finalize(admin, mine, "REPAIRED", "3.00").getResponse().getStatus());
        assertEquals(200, process(admin, others, "处理").getResponse().getStatus());
        assertEquals(200, finalize(admin, others, "UNREPAIRED", "0.00").getResponse().getStatus());

        assertEquals(1, getJson(user, "/api/v1/repair-records").path("total").asInt());
        assertEquals(2, getJson(admin, "/api/v1/repair-records").path("total").asInt());
        assertEquals(2, getJson(system, "/api/v1/repair-records").path("total").asInt());
        assertEquals(0, getJson(otherAdmin, "/api/v1/repair-records").path("total").asInt());

        long otherRecordId = jdbc.queryForObject(
                "SELECT rr.id FROM device_repair_record rr JOIN device_repair_report r ON r.id = rr.repair_report_id "
                        + "WHERE r.id = ?", Long.class, others);
        assertEquals(404, mvc.perform(get("/api/v1/repair-records/" + otherRecordId)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token)))
                .andReturn().getResponse().getStatus());
    }

    @Test
    void concurrentFinalizeOnlyOneRecord() throws Exception {
        long deviceId = devices.get(2);
        long reportId = report(user, deviceId, "并发完结");
        assertEquals(200, process(admin, reportId, "开始").getResponse().getStatus());
        int threads = 4;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> finalize(admin, reportId, "REPAIRED", "1.00").getResponse().getStatus());
        }
        List<Future<Integer>> futures = pool.invokeAll(tasks);
        pool.shutdown();
        int ok = 0;
        for (Future<Integer> future : futures) {
            if (future.get() == 200) {
                ok++;
            }
        }
        assertEquals(1, ok, "同一单的最终结果只能有一条");
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM device_repair_record WHERE repair_report_id = ?", Integer.class, reportId));
    }

    // ---- 辅助

    private int restrictFlag(long deviceId) {
        return jdbc.queryForObject("SELECT restrict_flag FROM asset_device WHERE id = ?", Integer.class, deviceId);
    }

    private long report(Login who, long deviceId, String fault) throws Exception {
        MvcResult result = reportRaw(who, deviceId, fault);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asText());
    }

    private MvcResult reportRaw(Login who, long deviceId, String fault) throws Exception {
        return mvc.perform(post("/api/v1/repair-reports")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceId\":\"" + deviceId + "\",\"faultDescription\":\""
                                + fault.replace("\"", "'") + "\"}"))
                .andReturn();
    }

    private MvcResult process(Login who, long reportId, String remark) throws Exception {
        return mvc.perform(post("/api/v1/repair-reports/" + reportId + "/processing")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"" + remark.replace("\"", "'") + "\"}"))
                .andReturn();
    }

    private MvcResult finalize(Login who, long reportId, String result, String cost) throws Exception {
        String body = "{\"repairerName\":\"S30 外修师傅\",\"result\":\"" + result + "\","
                + "\"resultDescription\":\"S30 结果说明\",\"cost\":\"" + cost + "\"}";
        return mvc.perform(post("/api/v1/repair-reports/" + reportId + "/result")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private long submitAndLend(List<Long> deviceIds) throws Exception {
        StringBuilder ids = new StringBuilder();
        for (Long device : deviceIds) {
            if (ids.length() > 0) {
                ids.append("\",\"");
            }
            ids.append(device);
        }
        String body = "{\"deviceIds\":[\"" + ids + "\"],\"purpose\":\"S30 借出\","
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

    private MvcResult registerReturn(Login who, long borrowId) throws Exception {
        return mvc.perform(post("/api/v1/device-returns")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"borrowId\":\"" + borrowId + "\",\"conditionNote\":\"外观完好\"}"))
                .andReturn();
    }

    private long createDevice(String assetNo) throws Exception {
        String body = "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + assetNo + " 设备\","
                + "\"deviceModelId\":\"" + modelId + "\",\"storageLocation\":\"S30 库位\"}";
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

    private JsonNode getJson(Login who, String path) throws Exception {
        MvcResult result = mvc.perform(get(path)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token)))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S30 账号", null).id());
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
        assertTrue(!csrf.isBlank());
        return new Login(200, session.getValue(), csrf, username);
    }

    private record Login(int status, String token, String csrf, String username) {
    }
}