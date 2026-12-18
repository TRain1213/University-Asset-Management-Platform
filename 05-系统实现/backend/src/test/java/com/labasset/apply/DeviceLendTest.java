package com.labasset.apply;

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
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S25 整单借出核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的五件事：
 * <ul>
 *   <li>只有 APPROVED 且未借出的单能办，逾期（预计归还不晚于借出时刻）给 409 且一条借用都不落；</li>
 *   <li>整单同一个借出时刻写每件 E09，借用人取申请人、办理人取会话用户；</li>
 *   <li>一件被占（有未结束借用）整单回滚，已处理的设备不留半次借出；</li>
 *   <li>并发争同一单只成一次，库内借用行与明细数一致；</li>
 *   <li>范围与载荷：USER/系统管理员 403、别实验室 404、缺幂等键 400、重复借出 409。</li>
 * </ul>
 * 临时数据一律 `S25C-` / `s25check.` 前缀，结束按前缀清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DeviceLendTest {

    private static final String PREFIX = "s25check.";
    private static final String CODE = "S25C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S25Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long adminId;
    private Login admin;
    private long labId;
    private long modelId;
    private long device1;
    private long device2;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);

        String username = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(username, PASSWORD, "S25 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(username, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S25 测试型号', ?, 'S25 厂商', '规格 25', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");
        device1 = createDevice(CODE + "D1", "S25 设备一");
        device2 = createDevice(CODE + "D2", "S25 设备二");
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE r FROM device_repair_report r JOIN asset_device d ON d.id = r.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE r FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE ar FROM audit_record ar JOIN device_apply a ON a.id = ar.device_apply_id "
                + "JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM device_apply_item i WHERE i.device_apply_id IN (SELECT a.id FROM device_apply a "
                + "JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE a FROM device_apply a JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE object_label_snapshot LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void lendWritesOneBorrowPerItemWithSameInstant() throws Exception {
        Login user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long userId = userIdOf(user);
        long applyId = submit(user, device1, device2);
        assertEquals(200, review(admin, applyId, "APPROVED", "同意借出").getResponse().getStatus());

        MvcResult lent = lend(admin, applyId, null);
        assertEquals(200, lent.getResponse().getStatus(), lent.getResponse().getContentAsString());
        JsonNode data = json.readTree(lent.getResponse().getContentAsString()).path("data");
        assertEquals("APPROVED", data.path("reviewStatus").asText());
        assertEquals("LENT", data.path("executionStatus").asText());
        assertEquals("BORROWED", data.path("progress").asText());
        assertFalse(data.path("lentAt").isNull(), "借出后 lentAt 不能为空");
        assertTrue(data.path("lentAt").asText().endsWith("Z"));
        assertEquals(2, data.path("items").size());
        for (JsonNode item : data.path("items")) {
            assertEquals("BORROWED", item.path("status").asText());
            assertFalse(item.path("borrowId").isNull(), "每件都该有借用 ID");
            assertTrue(item.path("returnId").isNull(), "还没归还就不该有归还 ID");
        }

        // 库内：一件一行，同一 borrowed_at，借用人=申请人，办理人=管理员
        assertEquals(2, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id IN (?, ?)", device1, device2));
        assertEquals(1, count("SELECT COUNT(DISTINCT borrowed_at) FROM asset_borrow WHERE asset_device_id IN (?, ?)",
                device1, device2));
        assertEquals(userId, num("SELECT borrower_id FROM asset_borrow WHERE asset_device_id = ?", device1));
        assertEquals(adminId, num("SELECT borrowed_by FROM asset_borrow WHERE asset_device_id = ?", device1));
        assertNull(jdbc.queryForObject("SELECT ended_at FROM asset_borrow WHERE asset_device_id = ?",
                LocalDateTime.class, device1), "刚借出不该有终结时间");
        // due_at 与申请单的 expected_return_at 一致；生成列 active_generated = 设备 ID
        assertEquals(2, count("SELECT COUNT(*) FROM asset_borrow b JOIN device_apply_item i ON i.id = b.device_apply_item_id "
                + "JOIN device_apply a ON a.id = i.device_apply_id WHERE a.id = ? AND b.due_at = a.expected_return_at", applyId),
                "两件都该按申请单的预计归还时刻落 due_at");
        assertEquals(device1, num("SELECT active_generated FROM asset_borrow WHERE asset_device_id = ?", device1));
        // 设备展示态随之变成已借出、不可借
        JsonNode device = deviceNode(device1);
        assertEquals("BORROWED", device.path("displayStatus").asText());
        assertFalse(device.path("canBorrow").asBoolean());
        // 留痕一条
        assertEquals(1, count("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_APPLY_LENT' AND object_id = ?", applyId));
    }

    @Test
    void unapprovedOverdueAndRepeatedLendAreRejected() throws Exception {
        Login user = registerAs(PREFIX + "rj" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long pending = submit(user, device1);
        assertEquals("STATE_CONFLICT", code(lend(admin, pending, null)), "未过审不能借出");
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device1));

        long rejected = submit(user, device2);
        assertEquals(200, review(admin, rejected, "REJECTED", "用途不符").getResponse().getStatus());
        assertEquals("STATE_CONFLICT", code(lend(admin, rejected, null)), "已驳回不能借出");
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device2));

        // 审核通过后把预计归还时间改到过去（模拟「审完放了几天才来领」）
        long overdue = submit(user, device1);
        assertEquals(200, review(admin, overdue, "APPROVED", "同意").getResponse().getStatus());
        jdbc.update("UPDATE device_apply SET submitted_at = ?, expected_return_at = ? WHERE id = ?",
                LocalDateTime.now(ZoneOffset.UTC).minusDays(10).withNano(0),
                LocalDateTime.now(ZoneOffset.UTC).minusHours(1).withNano(0), overdue);
        MvcResult late = lend(admin, overdue, null);
        assertEquals(409, late.getResponse().getStatus(), late.getResponse().getContentAsString());
        assertEquals("STATE_CONFLICT", json.readTree(late.getResponse().getContentAsString()).path("code").asText());
        assertTrue(json.readTree(late.getResponse().getContentAsString()).path("data").path("message").asText()
                .contains("预计归还时间已过"), "逾期提示要说清是时间过了、请另提申请");
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device1));
        assertEquals(0, count("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_APPLY_LENT' AND object_id = ?", overdue));

        // 正常路径之后重复借出
        jdbc.update("UPDATE device_apply SET submitted_at = ?, expected_return_at = ? WHERE id = ?",
                LocalDateTime.now(ZoneOffset.UTC).minusDays(1).withNano(0),
                LocalDateTime.now(ZoneOffset.UTC).plusDays(3).withNano(0), overdue);
        assertEquals(200, lend(admin, overdue, null).getResponse().getStatus());
        assertEquals("STATE_CONFLICT", code(lend(admin, overdue, null)), "已借出的单不能再借");
        assertEquals(1, count("SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", overdue));
        assertEquals(1, count("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_APPLY_LENT' AND object_id = ?", overdue));
    }

    @Test
    void oneBusyDeviceRollsBackWholeOrder() throws Exception {
        Login user = registerAs(PREFIX + "rb" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long userId = userIdOf(user);
        long applyId = submit(user, device1, device2);
        assertEquals(200, review(admin, applyId, "APPROVED", "同意").getResponse().getStatus());

        // 有人先把第二台借走了：借用在一条「别处来的」明细上，占住这台设备
        long foreignItem = insertForeignItem(userId);
        jdbc.update("INSERT INTO asset_borrow (device_apply_item_id, asset_device_id, borrower_id, borrowed_by, borrowed_at, due_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)", foreignItem, device2, userId, adminId,
                LocalDateTime.now(ZoneOffset.UTC).withNano(0),
                LocalDateTime.now(ZoneOffset.UTC).plusDays(5).withNano(0));

        MvcResult result = lend(admin, applyId, null);
        assertEquals(409, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        assertEquals("DEVICE_UNAVAILABLE", json.readTree(result.getResponse().getContentAsString()).path("code").asText());
        // 整单回滚：这台申请的两条明细一条借用都没有，第一台也没被占
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow b JOIN device_apply_item i ON i.id = b.device_apply_item_id "
                + "WHERE i.device_apply_id = ?", applyId));
        assertTrue(deviceNode(device1).path("canBorrow").asBoolean(), "回滚后第一台仍可借");
        assertEquals(0, count("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_APPLY_LENT' AND object_id = ?", applyId));
    }

    @Test
    void concurrentLendSucceedsExactlyOnce() throws Exception {
        Login user = registerAs(PREFIX + "cc" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user, device1);
        assertEquals(200, review(admin, applyId, "APPROVED", "同意").getResponse().getStatus());

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                start.await();
                return lend(admin, applyId, UUID.randomUUID().toString()).getResponse().getStatus();
            };
            futures.add(pool.submit(task));
        }
        start.countDown();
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
        pool.shutdown();

        assertEquals(1, ok, "并发借出只该成功一次");
        assertEquals(threads - 1, conflict, "其余都该是 409");
        assertEquals(1, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device1));
        assertEquals(1, count("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_APPLY_LENT' AND object_id = ?", applyId));
    }

    @Test
    void roleScopeAndPayloadGuards() throws Exception {
        Login user = registerAs(PREFIX + "ur" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        Login sysAdmin = registerAs(PREFIX + "sa" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        long otherLab = insertLab(CODE + "LAB9", 1);
        Login otherAdmin = registerAs(PREFIX + "oa" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLab);
        long applyId = submit(user, device1);
        assertEquals(200, review(admin, applyId, "APPROVED", "同意").getResponse().getStatus());

        assertEquals(403, lend(user, applyId, null).getResponse().getStatus(), "使用人员不能办借出");
        assertEquals(403, lend(sysAdmin, applyId, null).getResponse().getStatus(), "系统管理员不能办借出");
        assertEquals(404, lend(admin, applyId + 99999L, null).getResponse().getStatus(), "不存在的单");
        assertEquals(422, lend(admin, applyId, "备注" + "x".repeat(600)).getResponse().getStatus(), "备注超长");
        // 缺幂等键：写接口一律 400，且业务没执行
        MvcResult noKey = mvc.perform(post("/api/v1/device-applications/" + applyId + "/lend")
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", admin.csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}")
                .cookie(new Cookie(AuthCookies.SESSION, admin.token))).andReturn();
        assertEquals(400, noKey.getResponse().getStatus(), noKey.getResponse().getContentAsString());
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device1));

        assertEquals(200, lend(admin, applyId, null).getResponse().getStatus());
        assertEquals(1, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device1));
    }

    @Test
    void approvedApplyRejectedAfterDeviceReportedForRepair() throws Exception {
        Login user = registerAs(PREFIX + "rp" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user, device1);
        assertEquals(200, review(admin, applyId, "APPROVED", "同意").getResponse().getStatus());

        // 审核通过后、借出前设备被报修：锁内当前读必须拦住借出
        MvcResult report = postJson(user, "/api/v1/repair-reports",
                "{\"deviceId\":\"" + device1 + "\",\"faultDescription\":\"借出前突然故障\"}", null);
        assertEquals(200, report.getResponse().getStatus(), report.getResponse().getContentAsString());

        MvcResult lent = lend(admin, applyId, null);
        assertEquals(409, lent.getResponse().getStatus(), lent.getResponse().getContentAsString());
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device1));
    }

    // ---------- 造数 ----------

    private long submit(Login user, long... deviceIds) throws Exception {
        StringBuilder sb = new StringBuilder("{\"deviceIds\":[");
        for (int i = 0; i < deviceIds.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(deviceIds[i]).append('"');
        }
        sb.append("],\"purpose\":\"S25 用途\",\"expectedReturnAt\":\"")
                .append(ZonedDateTime.now(ZoneOffset.UTC).plusDays(7).withNano(0)).append("\"}");
        MvcResult created = postJson(user, "/api/v1/device-applications", sb.toString(), null);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createDevice(String assetNo, String name) throws Exception {
        MvcResult created = postJson(admin, "/api/v1/devices",
                "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + name + "\",\"deviceModelId\":\"" + modelId + "\"}", null);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    /** 造一条「别处来的」明细，专门承载那条外部借用（否则会撞同一明细的 uq_borrow_item）。 */
    private long insertForeignItem(long userId) {
        long foreignHeader = submitNoReview(userId);
        jdbc.update("INSERT INTO device_apply_item (device_apply_id, line_no, asset_device_id, asset_no_snapshot, "
                + "device_name_snapshot, model_name_snapshot, category_name_snapshot) "
                + "VALUES (?, 1, ?, ?, '外部占用设备', 'S25 外部型号', 'S25 外部类别')",
                foreignHeader, device2, CODE + "EXT");
        return num("SELECT id FROM device_apply_item WHERE device_apply_id = ? AND asset_device_id = ?", foreignHeader, device2);
    }

    private long submitNoReview(long userId) {
        jdbc.update("INSERT INTO device_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, "
                + "purpose, status, submitted_at, expected_return_at) "
                + "VALUES (?, ?, ?, 'S25 外部申请人', '演示实验室', '外部占用', 'APPROVED', ?, ?)",
                CODE + "EXT-" + UUID.randomUUID().toString().substring(0, 6), userId, labId,
                LocalDateTime.now(ZoneOffset.UTC).withNano(0),
                LocalDateTime.now(ZoneOffset.UTC).plusDays(5).withNano(0));
        return num("SELECT id FROM device_apply WHERE apply_no LIKE ? ORDER BY id DESC LIMIT 1", CODE + "EXT-%");
    }

    private long insertLab(String code, int enabled) {
        jdbc.update("INSERT INTO sys_lab (lab_code, name, location, enabled, remark) VALUES (?, ?, 'S25 楼', ?, 'S25 临时')",
                code, "S25 实验室 " + code, enabled);
        return jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, code);
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0 : value.longValue();
    }

    private long num(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0 : value.longValue();
    }

    private long userIdOf(Login who) {
        return num("SELECT id FROM sys_user WHERE username = ?", who.username);
    }

    private JsonNode deviceNode(long deviceId) throws Exception {
        MvcResult result = mvc.perform(get("/api/v1/devices/" + deviceId)
                .header("Origin", ORIGIN)
                .cookie(new Cookie(AuthCookies.SESSION, admin.token))).andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    // ---------- 请求与登录 ----------

    private MvcResult lend(Login who, long applyId, String remark) throws Exception {
        String body = remark == null ? "{}" : "{\"remark\":\"" + remark.replace("\"", "'") + "\"}";
        return postJson(who, "/api/v1/device-applications/" + applyId + "/lend", body, null);
    }

    private MvcResult review(Login who, long applyId, String decision, String opinion) throws Exception {
        String body = "{\"decision\":\"" + decision + "\",\"opinion\":\"" + opinion + "\"}";
        return postJson(who, "/api/v1/device-applications/" + applyId + "/review", body, null);
    }

    private MvcResult postJson(Login who, String path, String body, String key) throws Exception {
        MockHttpServletRequestBuilder builder = post(path)
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", key == null ? UUID.randomUUID().toString() : key)
                .cookie(new Cookie(AuthCookies.SESSION, who.token));
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn();
    }

    private String code(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        assertTrue(result.getResponse().getStatus() >= 400, "期待失败，实际 " + result.getResponse().getStatus() + " " + body);
        return json.readTree(body).path("code").asText();
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S25 账号", null).id());
        if (targetLab == null) {
            jdbc.update("UPDATE sys_user SET role = ? WHERE id = ?", role, id);
        } else {
            jdbc.update("UPDATE sys_user SET role = ?, lab_id = ? WHERE id = ?", role, targetLab, id);
        }
        Login login = login(username, PASSWORD);
        assertEquals(200, login.status);
        return login;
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
