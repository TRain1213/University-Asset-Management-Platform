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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S29 报修登记核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的六件事：
 * <ul>
 *   <li>提交即限制：报修单落库的同时 `asset_device.restrict_flag=1`，设备自此不可借；</li>
 *   <li>已借出设备照报，**借用关联不变**（借用人、`ended_at` 都没被动过），展示态成 BORROWED_REPAIRING；</li>
 *   <li>在借设备只有当前借用人能报，别人报 404（不泄露）；</li>
 *   <li>同设备开放报修唯一（并发也只成一条），`UNREPAIRED_LOCKED` 挡住「未修复又报一次」；</li>
 *   <li>范围：USER 只看本人、ASSET_ADMIN 看本实验室、SYSTEM_ADMIN 全量；写只给 USER；</li>
 *   <li>`sourceReturnId` 必须本人、同设备。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class RepairReportTest {

    private static final String PREFIX = "s29check.";
    private static final String CODE = "S29C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S29Passw0rd!1";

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
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S29 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");

        String adminName = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(adminName, PASSWORD, "S29 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(adminName, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S29 测试型号', ?, 'S29 厂商', '规格 29', 1, ?)", CODE + "MODEL1", categoryId, adminId);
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
    void reportCreatesRestrictionAndSnapshot() throws Exception {
        long deviceId = devices.get(0);
        MvcResult created = report(user, deviceId, "屏幕不亮，按电源无反应", null);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        JsonNode data = json.readTree(created.getResponse().getContentAsString()).path("data");
        assertEquals("REPORTED", data.path("status").asText());
        assertTrue(data.path("reportNo").asText().startsWith("RN-"));
        assertEquals(user.username, jdbc.queryForObject(
                "SELECT u.username FROM device_repair_report r JOIN sys_user u ON u.id = r.reporter_id WHERE r.id = ?",
                String.class, Long.valueOf(data.path("id").asText())));
        assertEquals("屏幕不亮，按电源无反应", data.path("faultDescription").asText());
        assertEquals(String.valueOf(deviceId), data.path("device").path("deviceId").asText());
        assertTrue(data.path("device").path("deviceName").asText().startsWith(CODE));
        assertTrue(data.has("processRemark") && data.path("processRemark").isNull());
        assertTrue(data.has("finalRecord") && data.path("finalRecord").isNull());

        assertEquals(1, jdbc.queryForObject("SELECT restrict_flag FROM asset_device WHERE id = ?", Integer.class, deviceId));

        JsonNode device = getJson(user, "/api/v1/devices/" + deviceId);
        assertEquals("REPAIRING", device.path("displayStatus").asText());
        assertEquals(false, device.path("canBorrow").asBoolean());
        assertEquals(true, device.path("repairRestricted").asBoolean());

        // 列表按单号能查到
        JsonNode page = getJson(user, "/api/v1/repair-reports?q=" + data.path("reportNo").asText());
        assertEquals(1, page.path("total").asInt());
        assertEquals(1, page.path("items").size());
    }

    @Test
    void borrowedDeviceKeepsBorrowAfterReport() throws Exception {
        long applyId = submitAndLend(List.of(devices.get(0)));
        long borrowId = borrowIdsOf(applyId).get(0);
        long borrowerId = jdbc.queryForObject("SELECT borrower_id FROM asset_borrow WHERE id = ?", Long.class, borrowId);

        MvcResult created = report(user, devices.get(0), "借出后外壳开裂", null);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        long reportId = Long.parseLong(json.readTree(created.getResponse().getContentAsString())
                .path("data").path("id").asText());

        // 借用关联原封不动
        assertEquals(borrowerId, jdbc.queryForObject("SELECT borrower_id FROM asset_borrow WHERE id = ?", Long.class, borrowId));
        assertNull(jdbc.queryForObject("SELECT ended_at FROM asset_borrow WHERE id = ?", LocalDateTime.class, borrowId));
        assertEquals("BORROWED_REPAIRING", getJson(user, "/api/v1/devices/" + devices.get(0)).path("displayStatus").asText());

        // 报修单能查到申请人
        JsonNode report = getJson(user, "/api/v1/repair-reports/" + reportId);
        assertEquals(user.username, jdbc.queryForObject(
                "SELECT u.username FROM device_repair_report r JOIN sys_user u ON u.id = r.reporter_id WHERE r.id = ?",
                String.class, reportId));
        assertEquals(borrowId, jdbc.queryForObject(
                "SELECT id FROM asset_borrow WHERE asset_device_id = ? AND ended_at IS NULL",
                Long.class, devices.get(0)));
    }

    @Test
    void onlyBorrowerCanReportBorrowedDevice() throws Exception {
        long applyId = submitAndLend(List.of(devices.get(0)));
        assertEquals(1, borrowIdsOf(applyId).size());
        assertEquals(404, report(otherUser, devices.get(0), "别人替我报", null).getResponse().getStatus());
        assertEquals(200, report(user, devices.get(0), "本人报修", null).getResponse().getStatus());
    }

    @Test
    void openReportUniqueAndUnrepairedLocked() throws Exception {
        long deviceId = devices.get(1);
        MvcResult first = report(user, deviceId, "第一次报修", null);
        assertEquals(200, first.getResponse().getStatus());
        long reportId = Long.parseLong(json.readTree(first.getResponse().getContentAsString())
                .path("data").path("id").asText());

        MvcResult second = report(user, deviceId, "再报一次", null);
        assertEquals(409, second.getResponse().getStatus());
        assertEquals("OPEN_REPORT_EXISTS", json.readTree(second.getResponse().getContentAsString()).path("code").asText());

        // 模拟 S30 的「修了但没修好」：报修单完成后限制仍在
        jdbc.update("UPDATE device_repair_report SET status = 'COMPLETED', closed_at = UTC_TIMESTAMP(6) WHERE id = ?", reportId);
        MvcResult third = report(user, deviceId, "修不好再报", null);
        assertEquals(409, third.getResponse().getStatus());
        assertEquals("UNREPAIRED_LOCKED", json.readTree(third.getResponse().getContentAsString()).path("code").asText());
    }

    @Test
    void concurrentReportsOnlyOneSucceeds() throws Exception {
        long deviceId = devices.get(2);
        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int index = i;
            tasks.add(() -> report(user, deviceId, "并发报修 " + index, null).getResponse().getStatus());
        }
        List<Future<Integer>> futures = pool.invokeAll(tasks);
        pool.shutdown();
        int ok = 0;
        int conflict = 0;
        for (Future<Integer> future : futures) {
            int status = future.get();
            if (status == 200) {
                ok++;
            } else if (status == 409) {
                conflict++;
            }
        }
        assertEquals(1, ok);
        assertEquals(threads - 1, conflict);
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = ?", Integer.class, deviceId));
        assertEquals(1, jdbc.queryForObject("SELECT restrict_flag FROM asset_device WHERE id = ?", Integer.class, deviceId));
    }

    @Test
    void disabledLabHidesDeviceFromReporter() throws Exception {
        Login user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        try {
            // 概设 §6「报修提交」要求先锁启用实验室行；停用时对使用人员一律「设备不存在」
            MvcResult disabled = report(user, devices.get(1), "停用实验室内报修", null);
            assertEquals(404, disabled.getResponse().getStatus(), disabled.getResponse().getContentAsString());
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = ?", Integer.class, devices.get(1)),
                    "被挡住的报修不能落单");
            assertEquals(0, jdbc.queryForObject(
                    "SELECT restrict_flag FROM asset_device WHERE id = ?", Integer.class, devices.get(1)),
                    "被挡住的报修不能置限制位");
        } finally {
            jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
        }
        assertEquals(200, report(user, devices.get(1), "恢复后报修", null).getResponse().getStatus());
    }

    @Test
    void unfinishedFiltersOnServerAcrossPages() throws Exception {
        // R3-01：只看未完结必须由服务端过滤，否则超出一页时后面的未完结记录会漏掉
        assertEquals(200, report(user, devices.get(0), "未完结 A", null).getResponse().getStatus());
        assertEquals(200, report(user, devices.get(1), "已完结 B", null).getResponse().getStatus());
        assertEquals(200, report(user, devices.get(2), "未完结 C", null).getResponse().getStatus());

        // 把 B 直接置为已完结（闭合时间必须一起写，避免 CHECK 不过）
        jdbc.update("UPDATE device_repair_report SET status = 'COMPLETED', closed_at = UTC_TIMESTAMP(6) "
                + "WHERE asset_device_id = ?", devices.get(1));

        JsonNode all = getJson(admin, "/api/v1/repair-reports?size=50");
        assertEquals(3, all.path("total").asInt(), "不带过滤时三条都在");

        JsonNode open = getJson(admin, "/api/v1/repair-reports?unfinished=true&size=1&page=1");
        assertEquals(2, open.path("total").asInt(), "total 是服务端数出的未完结总数，不是本页行数");
        assertEquals(1, open.path("items").size(), "每页一条");
        assertEquals(2, open.path("totalPages").asInt(), "3 条里 2 条未完结，按每页 1 条正好两页");
        for (JsonNode item : open.path("items")) {
            assertNotEquals("COMPLETED", item.path("status").asText(), "未完结过滤不能带已完结行");
        }

        JsonNode secondPage = getJson(admin, "/api/v1/repair-reports?unfinished=true&size=1&page=2");
        assertEquals(1, secondPage.path("items").size(), "第二页仍要能取到剩余未完结记录");
        assertNotEquals("COMPLETED", secondPage.path("items").get(0).path("status").asText());

        // 已完结那条也允许被排除在「只看未完结」之外、又不影响「全部」
        JsonNode falseFlag = getJson(admin, "/api/v1/repair-reports?unfinished=false&size=50");
        assertEquals(3, falseFlag.path("total").asInt(), "unfinished=false 等价不过滤");

        // 与 status 互斥、非法取值都要 422，而不是静悄悄忽略
        assertEquals(422, getRaw(admin, "/api/v1/repair-reports", "unfinished", "true", "status", "REPORTED")
                .getResponse().getStatus(), "unfinished 与 status 同时传要拒");
        assertEquals(422, getRaw(admin, "/api/v1/repair-reports", "unfinished", "maybe")
                .getResponse().getStatus(), "unfinished 只认 true/false/1/0");
    }

    @Test
    void rolesAndScopeFollowContract() throws Exception {
        long aId = report(user, devices.get(0), "用户 A 报修", null).getResponse().getStatus();
        assertEquals(200, aId);
        assertEquals(200, report(otherUser, devices.get(1), "用户 B 报修", null).getResponse().getStatus());

        // 写只给 USER
        assertEquals(403, report(admin, devices.get(2), "管理员代报", null).getResponse().getStatus());
        Login system = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals(403, report(system, devices.get(2), "系统管理员代报", null).getResponse().getStatus());

        // USER 只看本人
        JsonNode userPage = getJson(user, "/api/v1/repair-reports");
        assertEquals(1, userPage.path("total").asInt());
        long otherReportId = jdbc.queryForObject(
                "SELECT r.id FROM device_repair_report r JOIN sys_user u ON u.id = r.reporter_id WHERE u.username = ?",
                Long.class, otherUser.username);
        assertEquals(404, mvc.perform(get("/api/v1/repair-reports/" + otherReportId)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token)))
                .andReturn().getResponse().getStatus());

        // 资产管理员全量可见，系统管理员无权访问（403）
        assertEquals(2, getJson(admin, "/api/v1/repair-reports").path("total").asInt());
        assertEquals(403, mvc.perform(get("/api/v1/repair-reports").cookie(new Cookie(AuthCookies.SESSION, system.token))).andReturn().getResponse().getStatus());
        jdbc.update("UPDATE sys_lab SET lab_code = ? WHERE id = ?", CODE + "LAB3", otherLabId);
        Login otherAdmin = registerAs(PREFIX + "a" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLabId);
        assertEquals(2, getJson(otherAdmin, "/api/v1/repair-reports").path("total").asInt());
    }

    @Test
    void sourceReturnMustBeOwnAndSameDevice() throws Exception {
        long applyId = submitAndLend(List.of(devices.get(0), devices.get(1)));
        List<Long> borrowIds = borrowIdsOf(applyId);
        assertEquals(2, borrowIds.size());
        long returnD1 = Long.parseLong(json.readTree(registerReturn(user, borrowIds.get(0))
                .getResponse().getContentAsString()).path("data").path("id").asText());
        long returnD2 = Long.parseLong(json.readTree(registerReturn(user, borrowIds.get(1))
                .getResponse().getContentAsString()).path("data").path("id").asText());

        // 别人的归还记录 → 404
        assertEquals(404, report(otherUser, devices.get(2), "拿别人的归还单", String.valueOf(returnD1))
                .getResponse().getStatus());
        // 本人但设备不匹配 → 422
        MvcResult mismatch = report(user, devices.get(1), "归还单与设备不匹配", String.valueOf(returnD1));
        assertEquals(422, mismatch.getResponse().getStatus());
        // 本人同设备 → 200 且 sourceReturnId 回显
        MvcResult ok = report(user, devices.get(1), "归还时报修", String.valueOf(returnD2));
        assertEquals(200, ok.getResponse().getStatus(), ok.getResponse().getContentAsString());
        assertEquals(String.valueOf(returnD2),
                json.readTree(ok.getResponse().getContentAsString()).path("data").path("sourceReturnId").asText());
    }

    // ---- 辅助

    private MvcResult report(Login who, long deviceId, String fault, String sourceReturnId) throws Exception {
        StringBuilder body = new StringBuilder("{\"deviceId\":\"" + deviceId + "\",\"faultDescription\":\""
                + fault.replace("\"", "'") + "\"");
        if (sourceReturnId != null) {
            body.append(",\"sourceReturnId\":\"").append(sourceReturnId).append("\"");
        }
        body.append("}");
        MockHttpServletRequestBuilder builder = post("/api/v1/repair-reports")
                .header("Origin", ORIGIN)
                .cookie(new Cookie(AuthCookies.SESSION, who.token))
                .header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body.toString());
        return mvc.perform(builder).andReturn();
    }

    private long submitAndLend(List<Long> deviceIds) throws Exception {
        StringBuilder ids = new StringBuilder();
        for (Long device : deviceIds) {
            if (ids.length() > 0) {
                ids.append("\",\"");
            }
            ids.append(device);
        }
        String body = "{\"deviceIds\":[\"" + ids + "\"],\"purpose\":\"S29 借出\","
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
                + "\"deviceModelId\":\"" + modelId + "\",\"storageLocation\":\"S29 库位\"}";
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


    private MvcResult getRaw(Login who, String path, String k1, String v1) throws Exception {
        return mvc.perform(get(path).param(k1, v1)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token)))
                .andReturn();
    }

    private MvcResult getRaw(Login who, String path, String k1, String v1, String k2, String v2) throws Exception {
        return mvc.perform(get(path).param(k1, v1).param(k2, v2)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token)))
                .andReturn();
    }

    private JsonNode getJson(Login who, String path) throws Exception {
        MvcResult result = mvc.perform(get(path)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token)))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S29 账号", null).id());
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