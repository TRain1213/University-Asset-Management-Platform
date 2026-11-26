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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S21 设备申请核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的四件事：
 * <ul>
 *   <li>提交只落「申请 + 明细」，不预留设备（审核通过也不占，台账里没有任何借用）；</li>
 *   <li>锁序按「实验室行 → 设备行升序」走，停用的实验室与不可借的设备都在提交时被挡；</li>
 *   <li>三种状态（reviewStatus 持久化、executionStatus 与 progress 派生）在同一份读模型里自洽；</li>
 *   <li>数据范围：使用人员只看本人、资产管理员只看本实验室、系统管理员全量只读。</li>
 * </ul>
 * 临时数据一律 `S21C-` / `s21check.` 前缀，结束按前缀清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S21DeviceApplyLocalCheck {

    private static final String PREFIX = "s21check.";
    private static final String CODE = "S21C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S21Passw0rd!1";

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
        cleanup();   // 上一次跑到一半就失败时留下的残留先清掉，否则唯一键会撞在 setUp
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);

        String username = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(username, PASSWORD, "S21 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(username, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S21 测试型号', ?, 'S21 厂商', '规格 21', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");
        device1 = createDevice(CODE + "D1", "S21 设备一");
        device2 = createDevice(CODE + "D2", "S21 设备二");
    }

    @AfterEach
    void cleanup() {
        // 顺序：归还 → 借用 → 明细 → 申请 → 台账 → 设备 → 型号 → 会话/令牌 → 人 → 实验室
        jdbc.update("DELETE r FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM device_apply_item i WHERE i.device_apply_id IN (SELECT a.id FROM device_apply a "
                + "JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE a FROM device_apply a JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM device_apply WHERE apply_no LIKE ?", CODE + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        // S41 起提交也写留痕，删人前先把这些行删掉（fk_log_actor RESTRICT）
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void submitCreatesPendingWithoutReserving() throws Exception {
        Login user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);

        MvcResult created = postApply(user, createBody(device1, device2));
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        JsonNode data = json.readTree(created.getResponse().getContentAsString()).path("data");

        String applyNo = data.path("applyNo").asText();
        assertTrue(applyNo.startsWith("DA-"), applyNo);
        assertEquals("PENDING", data.path("reviewStatus").asText());
        assertEquals("WAIT_REVIEW", data.path("progress").asText());
        assertEquals("NOT_LENT", data.path("executionStatus").asText());
        assertEquals(2, data.path("itemCount").asInt());
        assertEquals(0, data.path("returnedCount").asInt());
        assertEquals(String.valueOf(labId), data.path("labId").asText());
        assertEquals("演示实验室", data.path("labNameSnapshot").asText());
        assertEquals("S21 用途", data.path("purpose").asText());
        assertTrue(data.path("submittedAt").asText().endsWith("Z"));
        assertTrue(data.path("lentAt").isNull());
        assertTrue(data.path("audit").isNull());
        assertEquals(2, data.path("items").size());
        for (JsonNode item : data.path("items")) {
            assertEquals("WAIT_LEND", item.path("status").asText());
            assertTrue(item.path("borrowId").isNull());
            assertTrue(item.path("returnId").isNull());
            assertEquals("演示设备分类", item.path("device").path("categoryName").asText());
            assertEquals("S21 测试型号", item.path("device").path("modelName").asText());
        }

        // 关键：不预留。库里只有一张申请 + 两行明细，没有任何借用
        long applyId = data.path("id").asLong();
        assertEquals(1, count("SELECT COUNT(*) FROM device_apply WHERE id = ?", applyId));
        assertEquals(2, count("SELECT COUNT(*) FROM device_apply_item WHERE device_apply_id = ?", applyId));
        assertEquals(0, count("SELECT COUNT(*) FROM asset_borrow WHERE asset_device_id IN (?, ?)", device1, device2));
        // 设备此刻仍可借：提交不改变可用性
        assertTrue(deviceNode(device1, admin).path("canBorrow").asBoolean());
    }

    @Test
    void badPayloadsAreRejectedBeforeAnyWrite() throws Exception {
        Login user = registerAs(PREFIX + "b" + UUID.randomUUID().toString().substring(0, 4), "USER", null);

        assertEquals("VALIDATION_FAILED", code(postApply(user, createBody(device1, device1))));   // 同一台设备两行
        assertEquals("NOT_FOUND", code(postApply(user, createBody(device1, 999999999L)))); // 设备不存在按契约是 404
        assertEquals(422, postApply(user, "{\"deviceIds\":[\"" + device1 + "\"],\"purpose\":\"x\",\"expectedReturnAt\":\"昨天\"}")
                .getResponse().getStatus());
        assertEquals(422, postApply(user, "{\"deviceIds\":[\"" + device1 + "\"],\"purpose\":\"x\",\"expectedReturnAt\":\""
                + pastTime() + "\"}").getResponse().getStatus());
        // 夹带白名单外字段（applicantId/labId）→ 422
        assertEquals(422, postApply(user, "{\"deviceIds\":[\"" + device1 + "\"],\"purpose\":\"x\",\"expectedReturnAt\":\""
                + futureTime() + "\",\"labId\":\"1\"}").getResponse().getStatus());
        // 资产管理员不能提交
        assertEquals("FORBIDDEN", code(postApply(admin, createBody(device1))));

        // 跨实验室：另一间启用实验室放一台设备
        long otherLab = insertLab(CODE + "LAB2", 1);
        long otherDevice = insertDeviceRaw(CODE + "X1", otherLab);
        assertEquals("VALIDATION_FAILED", code(postApply(user, createBody(device1, otherDevice))));

        // 上面这些失败一条都不该落库
        assertEquals(0, count("SELECT COUNT(*) FROM device_apply WHERE apply_no LIKE ?", CODE + "%"));
        assertEquals(0, count("SELECT COUNT(*) FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id "
                + "WHERE d.asset_no LIKE ?", CODE + "%"));
    }

    @Test
    void filtersAndScopesFollowContract() throws Exception {
        Login userA = registerAs(PREFIX + "fa" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        Login userB = registerAs(PREFIX + "fb" + UUID.randomUUID().toString().substring(0, 4), "USER", null);

        String applyA1 = createApply(userA, createBody(device1));
        String applyA2 = createApply(userA, createBody(device2));
        // 另一间实验室的申请：设备与申请人都在那边
        long otherLab = insertLab(CODE + "LAB3", 1);
        long otherDevice = insertDeviceRaw(CODE + "F3", otherLab);
        String applyB = createApply(userB, createBody(otherDevice));

        // 使用人员：只看本人
        JsonNode mine = listAs(userA, "/api/v1/device-applications", "size", "50");
        assertEquals(2, mine.path("total").asInt());
        assertEquals(2, mine.path("items").size());

        // 资产管理员：只看本实验室（A1/A2），B 的单子在别的实验室
        JsonNode labScoped = listAs(admin, "/api/v1/device-applications", "size", "50");
        assertEquals(2, labScoped.path("total").asInt());
        for (JsonNode item : labScoped.path("items")) {
            assertEquals(String.valueOf(labId), item.path("labId").asText());
        }

        // 系统管理员：全量
        Login sysAdmin = registerAs(PREFIX + "fs" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals(3, listAs(sysAdmin, "/api/v1/device-applications", "size", "50").path("total").asInt());

        // q 只匹配单号
        JsonNode byNo = listAs(sysAdmin, "/api/v1/device-applications", "q", applyA1);
        assertEquals(1, byNo.path("total").asInt());
        assertEquals(applyA1, byNo.path("items").get(0).path("applyNo").asText());
        assertEquals(0, listAs(sysAdmin, "/api/v1/device-applications", "q", "S21 用途").path("total").asInt());

        // 三个筛选项各自生效；分页 total 与 items 同源
        assertEquals(3, listAs(sysAdmin, "/api/v1/device-applications", "progress", "WAIT_REVIEW").path("total").asInt());
        assertEquals(3, listAs(sysAdmin, "/api/v1/device-applications", "reviewStatus", "PENDING").path("total").asInt());
        assertEquals(3, listAs(sysAdmin, "/api/v1/device-applications", "executionStatus", "NOT_LENT").path("total").asInt());
        assertEquals(0, listAs(sysAdmin, "/api/v1/device-applications", "executionStatus", "LENT").path("total").asInt());
        assertEquals(0, listAs(sysAdmin, "/api/v1/device-applications", "progress", "BORROWED").path("total").asInt());
        assertEquals("VALIDATION_FAILED", listAsCode(sysAdmin, "/api/v1/device-applications", "progress", "NOPE"));

        JsonNode page1 = listAs(sysAdmin, "/api/v1/device-applications", "size", "1", "page", "1");
        JsonNode page3 = listAs(sysAdmin, "/api/v1/device-applications", "size", "1", "page", "3");
        assertEquals(3, page1.path("total").asInt());
        assertEquals(1, page1.path("items").size());
        assertEquals(1, page3.path("items").size());
        assertEquals(3, page1.path("totalPages").asInt());
        // 排序固定：越晚提交越靠前
        assertEquals(applyB, page1.path("items").get(0).path("applyNo").asText());

        // 详情范围：B 的申请，A 看不到；资产管理员也看不到别实验室的
        long applyBId = idByNo(applyB);
        assertEquals(404, getApply(userA, applyBId).getResponse().getStatus());
        assertEquals(404, getApply(admin, applyBId).getResponse().getStatus());
        assertEquals(200, getApply(sysAdmin, applyBId).getResponse().getStatus());
        assertEquals(404, getApply(userA, idByNo(applyA2) + 999999).getResponse().getStatus());
    }

    @Test
    void unborrowableDeviceAndDisabledLabBlockSubmit() throws Exception {
        Login user = registerAs(PREFIX + "u2" + UUID.randomUUID().toString().substring(0, 4), "USER", null);

        // 设备被借出：提交直接 409 DEVICE_UNAVAILABLE，整张单都不落
        long applyItemId = insertApplyItem(device1);
        insertBorrow(applyItemId, device1);
        assertEquals("DEVICE_UNAVAILABLE", code(postApply(user, createBody(device2, device1))));
        assertEquals(0, count("SELECT COUNT(*) FROM device_apply a JOIN sys_user u ON u.id = a.applicant_id "
                + "WHERE u.username LIKE ? AND a.apply_no LIKE 'DA-%'", PREFIX + "%"), "不可借时不该落单");

        jdbc.update("UPDATE asset_borrow SET ended_at = UTC_TIMESTAMP(6) WHERE asset_device_id = ?", device1);
        assertEquals(200, postApply(user, createBody(device1, device2)).getResponse().getStatus());

        // 实验室停用：锁实验室行时就被挡（STATE_CONFLICT），不是等到设备校验
        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        assertEquals("STATE_CONFLICT", code(postApply(user, createBody(device2))));
        jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
        assertEquals(200, postApply(user, createBody(device2)).getResponse().getStatus());
    }

    @Test
    void sameIdempotencyKeyReplaysAndConflictIsRejected() throws Exception {
        Login user = registerAs(PREFIX + "i" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        String body = createBody(device1);
        String key = UUID.randomUUID().toString();

        MvcResult first = postApply(user, body, key);
        assertEquals(200, first.getResponse().getStatus(), first.getResponse().getContentAsString());
        long firstId = json.readTree(first.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult second = postApply(user, body, key);
        assertEquals(200, second.getResponse().getStatus(), second.getResponse().getContentAsString());
        assertEquals(firstId, json.readTree(second.getResponse().getContentAsString()).path("data").path("id").asLong());
        assertTrue("true".equalsIgnoreCase(second.getResponse().getHeader("Idempotent-Replayed")),
                "回放应带 Idempotent-Replayed 头，实际 " + second.getResponse().getHeader("Idempotent-Replayed"));
        assertEquals(1, count("SELECT COUNT(*) FROM device_apply a JOIN sys_user u ON u.id = a.applicant_id "
                + "WHERE u.username LIKE ? AND a.apply_no LIKE 'DA-%'", PREFIX + "%"));

        // 同一个键换载荷：409，不新建也不覆盖
        assertEquals("IDEMPOTENCY_CONFLICT", code(postApply(user, createBody(device2), key)));
        assertEquals(1, count("SELECT COUNT(*) FROM device_apply a JOIN sys_user u ON u.id = a.applicant_id "
                + "WHERE u.username LIKE ? AND a.apply_no LIKE 'DA-%'", PREFIX + "%"));
    }

    // ---------- 造数 ----------

    private String createBody(long... deviceIds) {
        StringBuilder sb = new StringBuilder("{\"deviceIds\":[");
        for (int i = 0; i < deviceIds.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(deviceIds[i]).append('"');
        }
        sb.append("],\"purpose\":\"S21 用途\",\"expectedReturnAt\":\"").append(futureTime()).append("\"}");
        return sb.toString();
    }

    private static String futureTime() {
        return ZonedDateTime.now(ZoneOffset.UTC).plusDays(7).withNano(0).toString();
    }

    private static String pastTime() {
        return ZonedDateTime.now(ZoneOffset.UTC).minusDays(1).withNano(0).toString();
    }

    private long createDevice(String assetNo, String name) throws Exception {
        MvcResult created = perform(post("/api/v1/devices"), admin,
                "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + name + "\",\"deviceModelId\":\"" + modelId + "\"}", null);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private String createApply(Login who, String body) throws Exception {
        MvcResult created = postApply(who, body);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("applyNo").asText();
    }

    private long idByNo(String applyNo) {
        return jdbc.queryForObject("SELECT id FROM device_apply WHERE apply_no = ?", Long.class, applyNo);
    }

    private long insertLab(String code, int enabled) {
        jdbc.update("INSERT INTO sys_lab (lab_code, name, location, enabled, remark) VALUES (?, ?, 'S21 楼', ?, 'S21 临时')",
                code, "S21 实验室 " + code, enabled);
        return jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, code);
    }

    private long insertDeviceRaw(String assetNo, long targetLab) {
        jdbc.update("INSERT INTO asset_device (asset_no, name, lab_id, device_model_id, restrict_flag, created_by) "
                + "VALUES (?, 'S21 直插设备', ?, ?, 0, ?)", assetNo, targetLab, modelId, adminId);
        long id = jdbc.queryForObject("SELECT id FROM asset_device WHERE asset_no = ?", Long.class, assetNo);
        jdbc.update("INSERT INTO ledger_entry (asset_device_id, maintained_by, maintained_at, remark) "
                + "VALUES (?, ?, UTC_TIMESTAMP(6), '直插')", id, adminId);
        return id;
    }

    private long insertApplyItem(long deviceId) {
        jdbc.update("INSERT INTO device_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, "
                + "purpose, status, submitted_at, expected_return_at) VALUES (?, ?, ?, 'S21 申请人', '演示实验室', "
                + "'直插用于借用', 'APPROVED', UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 7 DAY))",
                CODE + "RAW-" + UUID.randomUUID().toString().substring(0, 6), adminId, labId);
        long applyId = jdbc.queryForObject("SELECT id FROM device_apply WHERE applicant_id = ? ORDER BY id DESC LIMIT 1",
                Long.class, adminId);
        String assetNo = jdbc.queryForObject("SELECT asset_no FROM asset_device WHERE id = ?", String.class, deviceId);
        jdbc.update("INSERT INTO device_apply_item (device_apply_id, line_no, asset_device_id, asset_no_snapshot, "
                + "device_name_snapshot, model_name_snapshot, category_name_snapshot) "
                + "VALUES (?, 1, ?, ?, 'S21 设备', 'S21 测试型号', '演示设备分类')", applyId, deviceId, assetNo);
        return jdbc.queryForObject("SELECT id FROM device_apply_item WHERE device_apply_id = ?", Long.class, applyId);
    }

    private void insertBorrow(long applyItemId, long deviceId) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        jdbc.update("INSERT INTO asset_borrow (device_apply_item_id, asset_device_id, borrower_id, borrowed_by, borrowed_at, due_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)", applyItemId, deviceId, adminId, adminId, now, now.plusDays(7));
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0 : value.longValue();
    }

    private JsonNode deviceNode(long deviceId, Login who) throws Exception {
        MvcResult result = perform(get("/api/v1/devices/" + deviceId), who, null, null);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    // ---------- 请求与登录 ----------

    private String code(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        assertTrue(result.getResponse().getStatus() >= 400, "期待失败，实际 " + result.getResponse().getStatus() + " " + body);
        return json.readTree(body).path("code").asText();
    }

    private MvcResult perform(MockHttpServletRequestBuilder builder, Login who, String body, String idempotencyKey)
            throws Exception {
        builder.header("Origin", ORIGIN).header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", idempotencyKey == null ? UUID.randomUUID().toString() : idempotencyKey)
                .cookie(new Cookie(AuthCookies.SESSION, who.token));
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn();
    }

    private MvcResult postApply(Login who, String body) throws Exception {
        return perform(post("/api/v1/device-applications"), who, body, null);
    }

    private MvcResult postApply(Login who, String body, String key) throws Exception {
        return perform(post("/api/v1/device-applications"), who, body, key);
    }

    private MvcResult getApply(Login who, long applyId) throws Exception {
        return perform(get("/api/v1/device-applications/" + applyId), who, null, null);
    }

    private JsonNode listAs(Login who, String path, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        MvcResult result = perform(builder, who, null, null);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private String listAsCode(Login who, String path, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return code(perform(builder, who, null, null));
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S21 账号", null).id());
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
}
