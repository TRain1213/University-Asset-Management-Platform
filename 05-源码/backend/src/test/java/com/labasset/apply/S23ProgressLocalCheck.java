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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S23 本人申请进度查询核对（不叫 *Test，默认不跑）。
 *
 * <p>本步不加新接口——进度、审核事实、历史引用都长在 S21 的列表/详情上，
 * 这一步只是把「谁看得到什么、能看到哪一层」验实：
 * <ul>
 *   <li>使用人员只看本人单据，且能在本人视图里看到审核结论、意见、审核人与时刻；</li>
 *   <li>资产管理员按实验室范围看，并能从单号一路追到审核人；系统管理员全量只读；</li>
 *   <li>`progress` 与 `reviewStatus` 在列表与详情、筛选与投影之间始终自洽；</li>
 *   <li>借出与归还分支此时尚未实现，相关字段显式给空值，不假写已测。</li>
 * </ul>
 * 临时数据一律 `S23C-` / `s23check.` 前缀，结束按前缀清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S23ProgressLocalCheck {

    private static final String PREFIX = "s23check.";
    private static final String CODE = "S23C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S23Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long adminId;
    private Login admin;
    private String adminName;
    private long labId;
    private long modelId;
    private long device1;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);

        adminName = "S23 资产管理员";
        String username = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(username, PASSWORD, adminName, null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(username, PASSWORD);
        assertEquals(200, admin.status);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S23 测试型号', ?, 'S23 厂商', '规格 23', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");
        device1 = createDevice(CODE + "D1", "S23 设备一");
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
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void userSeesOwnProgressWithReviewFacts() throws Exception {
        Login user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user);

        // 审核前：待审核，审核事实为空
        JsonNode pending = detailAs(user, applyId);
        assertEquals("PENDING", pending.path("reviewStatus").asText());
        assertEquals("WAIT_REVIEW", pending.path("progress").asText());
        assertTrue(pending.path("audit").isNull());
        assertTrue(pending.path("lentAt").isNull());

        assertEquals(200, review(admin, applyId, "APPROVED", "同意，按时归还").getResponse().getStatus());

        JsonNode afterReview = detailAs(user, applyId);
        assertEquals("APPROVED", afterReview.path("reviewStatus").asText());
        assertEquals("WAIT_LEND", afterReview.path("progress").asText());
        assertEquals("NOT_LENT", afterReview.path("executionStatus").asText());
        assertEquals("APPROVED", afterReview.path("audit").path("decision").asText());
        assertEquals("同意，按时归还", afterReview.path("audit").path("opinion").asText());
        assertEquals(adminName, afterReview.path("audit").path("reviewer").path("name").asText());
        assertEquals(String.valueOf(adminId), afterReview.path("audit").path("reviewer").path("userId").asText());
        assertTrue(afterReview.path("audit").path("reviewedAt").asText().endsWith("Z"));
        // 借出尚未实现：相关字段显式给空，不假写
        assertTrue(afterReview.path("lentAt").isNull());
        for (JsonNode item : afterReview.path("items")) {
            assertEquals("WAIT_LEND", item.path("status").asText());
            assertTrue(item.path("borrowId").isNull());
            assertTrue(item.path("returnId").isNull());
        }

        // 列表视图与详情视图一致
        JsonNode listed = listAs(user, "size", "50").path("items").get(0);
        assertEquals(applyId, listed.path("id").asLong());
        assertEquals("APPROVED", listed.path("audit").path("decision").asText());
        assertEquals("同意，按时归还", listed.path("audit").path("opinion").asText());
    }

    @Test
    void userCannotSeeOthersProgress() throws Exception {
        Login owner = registerAs(PREFIX + "o" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        Login other = registerAs(PREFIX + "x" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(owner);
        assertEquals(200, review(admin, applyId, "APPROVED", "通过").getResponse().getStatus());

        assertEquals(404, getDetail(other, applyId).getResponse().getStatus());
        assertEquals(0, listAs(other, "size", "50").path("total").asInt());
        assertEquals(1, listAs(owner, "size", "50").path("total").asInt());
    }

    @Test
    void adminTracesFromApplyNumberToReviewer() throws Exception {
        Login user = registerAs(PREFIX + "a" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long applyId = submit(user);
        assertEquals(200, review(admin, applyId, "APPROVED", "台账已核对").getResponse().getStatus());
        String applyNo = jdbc.queryForObject("SELECT apply_no FROM device_apply WHERE id = ?", String.class, applyId);

        // 管理员按单号追：一条申请 → 审核结论、意见、审核人、时刻
        JsonNode traced = listAs(admin, "q", applyNo).path("items").get(0);
        assertEquals(applyNo, traced.path("applyNo").asText());
        assertEquals("台账已核对", traced.path("audit").path("opinion").asText());
        assertEquals(adminName, traced.path("audit").path("reviewer").path("name").asText());
        assertTrue(traced.path("audit").path("reviewedAt").asText().endsWith("Z"));
        assertEquals(userId(user, applyId), traced.path("applicant").path("userId").asText());

        // 系统管理员全量只读：能看，不能审
        Login sysAdmin = registerAs(PREFIX + "s" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals("APPROVED", detailAs(sysAdmin, applyId).path("reviewStatus").asText());
        assertEquals(403, review(sysAdmin, applyId, "REJECTED", "系统管理员越权").getResponse().getStatus());

        // 别实验室的管理员：按 404 处理，追不到任何东西
        long otherLab = insertLab(CODE + "L9", 1);
        Login otherAdmin = registerAs(PREFIX + "b" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLab);
        assertEquals(404, getDetail(otherAdmin, applyId).getResponse().getStatus());
        assertEquals(0, listAs(otherAdmin, "size", "50").path("total").asInt());
    }

    @Test
    void progressMirrorsReviewStatusEverywhere() throws Exception {
        Login user = registerAs(PREFIX + "p" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        long approved = submit(user);
        long rejected = submit(user);
        assertEquals(200, review(admin, approved, "APPROVED", "同意").getResponse().getStatus());
        assertEquals(200, review(admin, rejected, "REJECTED", "不符").getResponse().getStatus());

        assertEquals("WAIT_LEND", detailAs(user, approved).path("progress").asText());
        assertEquals("REJECTED", detailAs(user, rejected).path("progress").asText());

        assertEquals(1, listAs(admin, "progress", "WAIT_LEND").path("total").asInt());
        assertEquals(1, listAs(admin, "progress", "REJECTED").path("total").asInt());
        assertEquals(0, listAs(admin, "progress", "WAIT_REVIEW").path("total").asInt());
        assertEquals(2, listAs(admin, "size", "50").path("total").asInt());
    }

    // ---------- 造数 ----------

    private String userId(Login who, long applyId) {
        return String.valueOf(((Number) jdbc.queryForObject(
                "SELECT applicant_id FROM device_apply WHERE id = ?", Number.class, applyId)).longValue());
    }

    private long submit(Login user) throws Exception {
        String body = "{\"deviceIds\":[\"" + device1 + "\"],\"purpose\":\"S23 用途\",\"expectedReturnAt\":\""
                + ZonedDateTime.now(ZoneOffset.UTC).plusDays(7).withNano(0) + "\"}";
        MvcResult created = postJson(user, "/api/v1/device-applications", body);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createDevice(String assetNo, String name) throws Exception {
        MvcResult created = postJson(admin, "/api/v1/devices",
                "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + name + "\",\"deviceModelId\":\"" + modelId + "\"}");
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long insertLab(String code, int enabled) {
        jdbc.update("INSERT INTO sys_lab (lab_code, name, location, enabled, remark) VALUES (?, ?, 'S23 楼', ?, 'S23 临时')",
                code, "S23 实验室 " + code, enabled);
        return jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, code);
    }

    // ---------- 请求与登录 ----------

    private JsonNode detailAs(Login who, long applyId) throws Exception {
        MvcResult result = getDetail(who, applyId);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private MvcResult getDetail(Login who, long applyId) throws Exception {
        return mvc.perform(get("/api/v1/device-applications/" + applyId)
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", who.csrf)
                .cookie(new Cookie(AuthCookies.SESSION, who.token))).andReturn();
    }

    private JsonNode listAs(Login who, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get("/api/v1/device-applications");
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        MvcResult result = mvc.perform(builder
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", who.csrf)
                .cookie(new Cookie(AuthCookies.SESSION, who.token))).andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private MvcResult review(Login who, long applyId, String decision, String opinion) throws Exception {
        return postJson(who, "/api/v1/device-applications/" + applyId + "/review",
                "{\"decision\":\"" + decision + "\",\"opinion\":\"" + opinion + "\"}");
    }

    private MvcResult postJson(Login who, String path, String body) throws Exception {
        return mvc.perform(post(path)
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .cookie(new Cookie(AuthCookies.SESSION, who.token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)).andReturn();
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S23 账号", null).id());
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
