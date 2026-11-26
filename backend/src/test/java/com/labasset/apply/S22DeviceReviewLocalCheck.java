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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S22 一级审核核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的四件事：
 * <ul>
 *   <li>只有持久状态 PENDING 能转 APPROVED/REJECTED，且审核不占设备、不动库存；</li>
 *   <li>审核事实（人、意见、时刻）与状态迁移同事务落库，`audit_record` 一单一条；</li>
 *   <li>并发审核只接受一次有效转换，其余 409；</li>
 *   <li>范围：只有本实验室的资产管理员能审，使用人员与系统管理员都不行，跨实验室按 404。</li>
 * </ul>
 * 临时数据一律 `S22C-` / `s22check.` 前缀，结束按前缀清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S22DeviceReviewLocalCheck {

    private static final String PREFIX = "s22check.";
    private static final String CODE = "S22C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S22Passw0rd!1";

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
        adminId = Long.valueOf(authService.register(username, PASSWORD, "S22 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(username, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S22 测试型号', ?, 'S22 厂商', '规格 22', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");
        device1 = createDevice(CODE + "D1", "S22 设备一");
        device2 = createDevice(CODE + "D2", "S22 设备二");

        // 一条临时耗材：审核不该碰库存，用它把「库存数值不变」测成可断言的东西
        long conCatId = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = 'DEMO-CON-CAT-01'", Long.class);
        jdbc.update("INSERT INTO consumable (item_code, name, lab_id, consumable_category_id, specification, unit, stock, "
                + "warning_threshold, enabled, created_by) VALUES (?, 'S22 临时耗材', ?, ?, '规格', '个', 10, 2, 1, ?)",
                CODE + "CON1", labId, conCatId, adminId);
    }

    @AfterEach
    void cleanup() {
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
        jdbc.update("DELETE FROM consumable WHERE item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE object_label_snapshot LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void disabledLabBlocksReviewEvenForApprovedScope() throws Exception {
        Login user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user, device1);

        // 停用实验室（管理员自己的 lab）后审核必须被挡：概设 §6 要求「锁启用实验室行」
        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        try {
            MvcResult blocked = review(admin, applyId, "APPROVED", "停用后再审");
            assertEquals(409, blocked.getResponse().getStatus(), blocked.getResponse().getContentAsString());
            assertEquals("STATE_CONFLICT", codeOf(blocked.getResponse().getContentAsString()));
            assertEquals("PENDING", jdbc.queryForObject(
                    "SELECT status FROM device_apply WHERE id = ?", String.class, applyId),
                    "被挡住的审核不能留下结论");
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", Integer.class, applyId));
        } finally {
            jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
        }

        // 实验室恢复启用后仍可正常审核
        assertEquals(200, review(admin, applyId, "APPROVED", "恢复后审").getResponse().getStatus());
    }

    @Test
    void approveKeepsDeviceFreeAndRecordsAudit() throws Exception {
        Login user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user, device1, device2);
        int stockBefore = stockOfTempConsumable();

        MvcResult reviewed = review(admin, applyId, "APPROVED", "  同意借用  ");
        assertEquals(200, reviewed.getResponse().getStatus(), reviewed.getResponse().getContentAsString());
        JsonNode data = json.readTree(reviewed.getResponse().getContentAsString()).path("data");
        assertEquals("APPROVED", data.path("reviewStatus").asText());
        assertEquals("WAIT_LEND", data.path("progress").asText());
        assertEquals("NOT_LENT", data.path("executionStatus").asText());
        assertEquals(2, data.path("itemCount").asInt());
        assertEquals("APPROVED", data.path("audit").path("decision").asText());
        assertEquals("同意借用", data.path("audit").path("opinion").asText(), "意见应去掉首尾空白");
        assertEquals(String.valueOf(adminId), data.path("audit").path("reviewer").path("userId").asText());
        assertTrue(data.path("audit").path("reviewedAt").asText().endsWith("Z"));

        // 审核事实与状态迁移都落库，且一单只有一条结论
        assertEquals(1, count("SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", applyId));
        assertEquals("同意借用", jdbc.queryForObject(
                "SELECT reason FROM audit_record WHERE device_apply_id = ?", String.class, applyId));
        assertEquals(adminId, ((Number) jdbc.queryForObject(
                "SELECT reviewer_id FROM audit_record WHERE device_apply_id = ?", Number.class, applyId)).longValue());
        assertEquals("APPROVED", jdbc.queryForObject("SELECT status FROM device_apply WHERE id = ?", String.class, applyId));
        // 审核不占设备、不动库存
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id IN (?, ?)", device1, device2));
        assertTrue(deviceNode(device1).path("canBorrow").asBoolean());
        assertEquals(stockBefore, stockOfTempConsumable());
        // 留痕各一条
        assertEquals(1, count("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_APPLY_APPROVED' AND object_id = ?", applyId));
    }

    @Test
    void rejectMarksRejectedAndNeverLooksApproved() throws Exception {
        Login user = registerAs(PREFIX + "rj" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user, device1);

        JsonNode data = json.readTree(review(admin, applyId, "REJECTED", "用途与课程不符").getResponse().getContentAsString())
                .path("data");
        assertEquals("REJECTED", data.path("reviewStatus").asText());
        assertEquals("REJECTED", data.path("progress").asText());
        assertEquals("NOT_LENT", data.path("executionStatus").asText());
        assertEquals("REJECTED", data.path("audit").path("decision").asText());
        assertEquals("REJECTED", jdbc.queryForObject("SELECT status FROM device_apply WHERE id = ?", String.class, applyId));
        // 驳回不会产生借用，设备仍可借（借出守门在 S23，那里还要再挡一次 REJECTED）
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id = ?", device1));
        assertTrue(deviceNode(device1).path("canBorrow").asBoolean());
        assertEquals(1, count("SELECT COUNT(*) FROM biz_log WHERE action = 'DEVICE_APPLY_REJECTED' AND object_id = ?", applyId));
    }

    @Test
    void onlyPendingCanBeReviewed() throws Exception {
        Login user = registerAs(PREFIX + "tw" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user, device1);
        assertEquals(200, review(admin, applyId, "APPROVED", "第一次通过").getResponse().getStatus());

        assertEquals("STATE_CONFLICT", code(review(admin, applyId, "APPROVED", "第二次通过")));
        assertEquals("STATE_CONFLICT", code(review(admin, applyId, "REJECTED", "改判驳回")));
        assertEquals(1, count("SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", applyId));
        assertEquals("APPROVED", jdbc.queryForObject("SELECT status FROM device_apply WHERE id = ?", String.class, applyId));
        assertEquals(1, count("SELECT COUNT(*) FROM biz_log WHERE object_id = ? AND object_type = 'DEVICE_APPLY' "
                + "AND action IN ('DEVICE_APPLY_APPROVED','DEVICE_APPLY_REJECTED')", applyId));
    }

    @Test
    void concurrentReviewAcceptsExactlyOne() throws Exception {
        Login user = registerAs(PREFIX + "cc" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user, device1);

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final boolean approve = i % 2 == 0;
            Callable<Integer> task = () -> {
                start.await();
                return review(admin, applyId, approve ? "APPROVED" : "REJECTED", "并发第 " + System.nanoTime()).getResponse().getStatus();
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

        assertEquals(1, ok, "并发审核只该有一次成功");
        assertEquals(threads - 1, conflict, "其余都该是 409 状态冲突");
        assertEquals(1, count("SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", applyId));
        assertEquals(1, count("SELECT COUNT(*) FROM biz_log WHERE action IN ('DEVICE_APPLY_APPROVED','DEVICE_APPLY_REJECTED') AND object_id = ?", applyId));
    }

    @Test
    void roleScopeAndPayloadGuards() throws Exception {
        long otherLab = insertLab(CODE + "LAB9", 1);
        Login otherAdmin = registerAs(PREFIX + "oa" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLab);
        Login user = registerAs(PREFIX + "ur" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        Login sysAdmin = registerAs(PREFIX + "sa" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        long applyId = submit(user, device1);

        assertEquals(403, review(user, applyId, "APPROVED", "使用人员越权").getResponse().getStatus());
        assertEquals(403, review(sysAdmin, applyId, "APPROVED", "系统管理员越权").getResponse().getStatus());
        assertEquals(404, review(otherAdmin, applyId, "APPROVED", "别实验室").getResponse().getStatus());
        assertEquals(404, review(admin, applyId + 99999L, "APPROVED", "不存在").getResponse().getStatus());
        assertEquals(422, review(admin, applyId, "APPROVED", "   ").getResponse().getStatus());
        assertEquals(422, review(admin, applyId, "PASS", "非法结论").getResponse().getStatus());
        // 上面这些失败都不该留下审核事实
        assertEquals(0, count("SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", applyId));
        assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM device_apply WHERE id = ?", String.class, applyId));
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
        sb.append("],\"purpose\":\"S22 用途\",\"expectedReturnAt\":\"")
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

    private int stockOfTempConsumable() {
        Integer stock = jdbc.queryForObject(
                "SELECT stock FROM consumable WHERE item_code = ?", Integer.class, CODE + "CON1");
        return stock == null ? 0 : stock;
    }

    private long insertLab(String code, int enabled) {
        jdbc.update("INSERT INTO sys_lab (lab_code, name, location, enabled, remark) VALUES (?, ?, 'S22 楼', ?, 'S22 临时')",
                code, "S22 实验室 " + code, enabled);
        return jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, code);
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0 : value.longValue();
    }

    private JsonNode deviceNode(long deviceId) throws Exception {
        MvcResult result = postGet("/api/v1/devices/" + deviceId);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    // ---------- 请求与登录 ----------

    private MvcResult review(Login who, long applyId, String decision, String opinion) throws Exception {
        String body = "{\"decision\":\"" + decision + "\",\"opinion\":\"" + opinion.replace("\"", "'") + "\"}";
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

    private MvcResult postGet(String path) throws Exception {
        return mvc.perform(get(path)
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", admin.csrf)
                .cookie(new Cookie(AuthCookies.SESSION, admin.token))).andReturn();
    }

    private String code(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        assertTrue(result.getResponse().getStatus() >= 400, "期待失败，实际 " + result.getResponse().getStatus() + " " + body);
        return json.readTree(body).path("code").asText();
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S22 账号", null).id());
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
            return new Login(result.getResponse().getStatus(), null, null);
        }
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        String csrf = data.path("csrfToken").asText();
        assertNotNull(csrf);
        assertFalse(csrf.isBlank());
        return new Login(200, session.getValue(), csrf);
    }

    private record Login(int status, String token, String csrf) {
    }

    private String codeOf(String body) throws Exception {
        return json.readTree(body).path("code").asText();
    }
}
