package com.labasset.consume;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S34 本机真库核对：耗材领用申请与审核（API-076—079）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不碰真库；显式执行：
 * {@code mvn -B test -Dtest=S34ConsumableApplyLocalCheck}。
 *
 * <p>覆盖施工单自检：提交后审核状态 PENDING 且不扣库不预留；同一申请不能重复审核；
 * 通过即全额、驳回不写批准量；列表范围与筛选和详情一致。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S34ConsumableApplyLocalCheck {

    private static final String PREFIX = "s34check.";
    private static final String CODE = "S34C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S34Passw0rd!1";
    private static final String DISPLAY = "S34 账号";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long labId;
    private long otherLabId;
    private long categoryId;
    private Login admin;
    private Login otherAdmin;
    private Login user;
    private Login otherUser;
    private Login sysadmin;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = 'DEMO-CON-CAT-01'", Long.class);
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S34 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");
        admin = registerAs(PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", labId);
        otherAdmin = registerAs(PREFIX + "oa" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLabId);
        user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        otherUser = registerAs(PREFIX + "u2" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        sysadmin = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE it FROM consumable_apply_item it JOIN consumable_apply a ON a.id = it.consumable_apply_id "
                + "WHERE a.applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM audit_record WHERE consumable_apply_id IN "
                + "(SELECT id FROM consumable_apply WHERE applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?))",
                PREFIX + "%");
        jdbc.update("DELETE FROM consumable_apply WHERE applicant_id IN "
                + "(SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN consumable c ON c.id = l.consumable_id WHERE c.item_code LIKE ?",
                CODE + "%");
        jdbc.update("DELETE FROM consumable WHERE item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE lab_code = 'DEMO-LAB-01'");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void submitCreatesPendingApplyWithoutTouchingStock() throws Exception {
        long consumableId = newConsumable(CODE + "A1", "S34 移液枪头", "1000 支/盒", "支", 5);
        String key = UUID.randomUUID().toString();

        MvcResult result = postApply(user, consumableId, 7, "S34 实验耗材", key);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        long applyId = Long.parseLong(data.path("id").asText());

        assertTrue(data.path("applyNo").asText().startsWith("CA-"), "单号由服务端生成：" + data.path("applyNo").asText());
        assertEquals("PENDING", data.path("reviewStatus").asText());
        assertEquals("NOT_ISSUED", data.path("executionStatus").asText());
        assertEquals("WAIT_REVIEW", data.path("progress").asText());
        assertEquals(String.valueOf(labId), data.path("labId").asText());
        assertEquals("演示实验室", data.path("labNameSnapshot").asText());
        assertEquals(DISPLAY, data.path("applicant").path("name").asText());
        assertTrue(data.path("submittedAt").asText().endsWith("Z"), "submittedAt 必须是 UTC Z");
        assertEquals(1, data.path("items").size(), "一次一种品目，明细恰一行");
        JsonNode line = data.path("items").get(0);
        assertEquals(7, line.path("appliedQuantity").asLong());
        assertTrue(line.path("approvedQuantity").isNull(), "待审不写批准量");
        assertEquals("支", line.path("consumable").path("unit").asText(), "单位取品目快照");
        assertEquals(CODE + "A1", line.path("consumable").path("code").asText());
        assertTrue(data.path("audit").isNull(), "待审不伪造审核人");
        assertTrue(data.path("issuedAt").isNull(), "未发放 issuedAt 必须为 null");
        assertTrue(data.path("issueOrderId").isNull());

        assertEquals(0L, stock(consumableId), "提交不扣库");
        assertEquals(0, recordCount(consumableId), "提交不写流水");
        assertEquals("PENDING", jdbc.queryForObject("SELECT status FROM consumable_apply WHERE id = ?", String.class, applyId));
        assertNull(jdbc.queryForObject("SELECT approved_quantity FROM consumable_apply_item WHERE consumable_apply_id = ?",
                Integer.class, applyId), "approved_quantity 保持 NULL");

        MvcResult replay = postApply(user, consumableId, 7, "S34 实验耗材", key);
        assertEquals(200, replay.getResponse().getStatus());
        assertEquals(String.valueOf(applyId), json.readTree(replay.getResponse().getContentAsString())
                .path("data").path("id").asText(), "同键重放返回同一张单");
        assertEquals("true", replay.getResponse().getHeader("Idempotent-Replayed"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM consumable_apply WHERE applicant_id = "
                + "(SELECT id FROM sys_user WHERE username = ?)", Integer.class, user.username), "重放不新建单据");
    }

    @Test
    void invalidSubmissionsRejected() throws Exception {
        long consumableId = newConsumable(CODE + "B1", "S34 手套", "中号", "双", 3);

        assertEquals(422, postApplyRaw(user, "{\"consumableId\":\"" + consumableId + "\",\"quantity\":0,\"purpose\":\"用\"}", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(422, postApplyRaw(user, "{\"consumableId\":\"" + consumableId + "\",\"quantity\":2147483648,\"purpose\":\"用\"}", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(422, postApplyRaw(user, "{\"consumableId\":\"" + consumableId + "\",\"quantity\":1,\"purpose\":\"\"}", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(422, postApplyRaw(user, "{\"consumableId\":\"abc\",\"quantity\":1,\"purpose\":\"用\"}", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(422, postApplyRaw(user, "{\"consumableId\":\"" + consumableId + "\",\"quantity\":1,\"purpose\":\"用\",\"unit\":\"盒\"}", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(404, postApply(user, 999999999L, 1, "用", UUID.randomUUID().toString()).getResponse().getStatus(), "不存在的品目");
        assertEquals(403, postApply(admin, consumableId, 1, "用", UUID.randomUUID().toString()).getResponse().getStatus(), "资产管理员不能提交领用");
        assertEquals(403, postApply(sysadmin, consumableId, 1, "用", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(400, postApplyRaw(user, "{\"consumableId\":\"" + consumableId + "\",\"quantity\":1,\"purpose\":\"用\"}", null).getResponse().getStatus(), "缺幂等键");
        assertEquals(403, mvc.perform(post("/api/v1/consumable-applications")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, user.token))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consumableId\":\"" + consumableId + "\",\"quantity\":1,\"purpose\":\"用\"}"))
                .andReturn().getResponse().getStatus(), "缺 CSRF");

        setConsumableStatus(consumableId, "DISABLED");
        assertEquals(409, postApply(user, consumableId, 1, "用", UUID.randomUUID().toString()).getResponse().getStatus(), "停用品目不能申请");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM consumable_apply WHERE applicant_id = "
                + "(SELECT id FROM sys_user WHERE username = ?)", Integer.class, user.username), "失败不落单据");
    }

    @Test
    void reviewApprovesFullQuantity() throws Exception {
        long consumableId = newConsumable(CODE + "C1", "S34 离心管", "50 支/包", "包", 5);
        long applyId = createApply(user, consumableId, 7, "S34 审核通过");

        MvcResult result = review(admin, applyId, "APPROVED", "同意发放", UUID.randomUUID().toString());
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");

        assertEquals("APPROVED", data.path("reviewStatus").asText());
        assertEquals("NOT_ISSUED", data.path("executionStatus").asText(), "审核不产生发放单");
        assertEquals("WAIT_ISSUE", data.path("progress").asText());
        assertEquals(7, data.path("items").get(0).path("approvedQuantity").asLong(), "通过即全额");
        JsonNode audit = data.path("audit");
        assertFalse(audit.isNull(), "审核后必须带审核记录");
        assertEquals("APPROVED", audit.path("decision").asText());
        assertEquals("同意发放", audit.path("opinion").asText());
        assertEquals(DISPLAY, audit.path("reviewer").path("name").asText());
        assertTrue(audit.path("reviewedAt").asText().endsWith("Z"));
        assertTrue(data.path("issuedAt").isNull(), "未发放不上时间");

        assertEquals(0L, stock(consumableId), "审核不扣库");
        assertEquals(0, recordCount(consumableId), "审核不写流水");

        JsonNode detail = getJson(user, "/api/v1/consumable-applications/" + applyId);
        assertEquals("APPROVED", detail.path("reviewStatus").asText(), "本人可读自己单据");
        assertEquals("WAIT_ISSUE", detail.path("progress").asText());
    }

    @Test
    void reviewRejectsSingleShotAndScopesApply() throws Exception {
        long consumableId = newConsumable(CODE + "D1", "S34 手套盒", "100 只/盒", "盒", 2);
        long rejectId = createApply(user, consumableId, 3, "S34 驳回用例");

        assertEquals(200, review(admin, rejectId, "REJECTED", "实验不需要", UUID.randomUUID().toString()).getResponse().getStatus());
        JsonNode rejected = getJson(user, "/api/v1/consumable-applications/" + rejectId);
        assertEquals("REJECTED", rejected.path("reviewStatus").asText());
        assertEquals("REJECTED", rejected.path("progress").asText());
        assertTrue(rejected.path("items").get(0).path("approvedQuantity").isNull(), "驳回不写批准量");
        assertEquals(409, review(admin, rejectId, "APPROVED", "再改一次", UUID.randomUUID().toString()).getResponse().getStatus(), "单次不可重写");
        assertEquals(404, review(otherAdmin, rejectId, "APPROVED", "跨 lab", UUID.randomUUID().toString()).getResponse().getStatus(), "越界按 404");
        assertEquals(403, review(user, rejectId, "APPROVED", "自己审", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(403, review(sysadmin, rejectId, "APPROVED", "系统管理员", UUID.randomUUID().toString()).getResponse().getStatus());

        long concurrentId = createApply(user, consumableId, 5, "S34 并发审核");
        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch gate = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String opinion = "并发 " + i;
            tasks.add(() -> {
                gate.await();
                return review(admin, concurrentId, "APPROVED", opinion, UUID.randomUUID().toString()).getResponse().getStatus();
            });
        }
        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        gate.countDown();
        int success = 0;
        int conflict = 0;
        for (Future<Integer> future : futures) {
            int status = future.get();
            if (status == 200) {
                success++;
            } else if (status == 409) {
                conflict++;
            }
        }
        pool.shutdown();
        assertEquals(1, success, "并发审核只能成功一次");
        assertEquals(5, conflict, "其余全部按已审核冲突拒绝");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM audit_record WHERE consumable_apply_id = ?",
                Integer.class, concurrentId), "审核记录只写一条");
    }

    @Test
    void listScopesAndFilters() throws Exception {
        long consumableId = newConsumable(CODE + "E1", "S34 吸头", "盒", "盒", 1);
        long mine = createApply(user, consumableId, 2, "S34 我的");
        long second = createApply(user, consumableId, 1, "S34 我的第二张");
        long others = createApply(otherUser, consumableId, 4, "S34 别人的");
        assertEquals(200, review(admin, second, "APPROVED", "同意", UUID.randomUUID().toString()).getResponse().getStatus());

        JsonNode minePage = getJson(user, "/api/v1/consumable-applications");
        assertEquals(2, minePage.path("total").asLong(), "使用人员只看到本人单据");
        assertEquals(404, getRaw(user, "/api/v1/consumable-applications/" + others).getResponse().getStatus(), "他人单据 404");

        JsonNode adminPage = getJson(admin, "/api/v1/consumable-applications");
        assertTrue(adminPage.path("total").asLong() >= 3, "资产管理员看到本 lab 全部单据");
        assertEquals(0, getJson(otherAdmin, "/api/v1/consumable-applications").path("total").asLong(), "别的 lab 看不到");

        JsonNode sysPage = getJson(sysadmin, "/api/v1/consumable-applications");
        assertTrue(sysPage.path("total").asLong() >= 3, "系统管理员全量只读");
        assertEquals(403, review(sysadmin, mine, "APPROVED", "越权", UUID.randomUUID().toString()).getResponse().getStatus());

        String applyNo = getJson(user, "/api/v1/consumable-applications/" + mine).path("applyNo").asText();
        JsonNode byNo = getJson(user, "/api/v1/consumable-applications", "q", applyNo);
        assertEquals(1, byNo.path("total").asLong(), "q 按单号过滤");
        assertEquals(1, getJson(user, "/api/v1/consumable-applications", "reviewStatus", "APPROVED").path("total").asLong());
        assertEquals(1, getJson(user, "/api/v1/consumable-applications", "progress", "WAIT_ISSUE").path("total").asLong());
        assertEquals(2, getJson(user, "/api/v1/consumable-applications", "executionStatus", "NOT_ISSUED").path("total").asLong());
        assertEquals(422, getRaw(user, "/api/v1/consumable-applications", "reviewStatus", "DONE").getResponse().getStatus());
        assertEquals(422, getRaw(user, "/api/v1/consumable-applications", "size", "101").getResponse().getStatus());
        assertEquals(0, getJson(user, "/api/v1/consumable-applications", "page", "9").path("items").size(), "页码超尾空列表");
    }

    @Test
    void stoppedLabBlocksNewApplyButHistoryReadable() throws Exception {
        long consumableId = newConsumable(CODE + "F1", "S34 滤纸", "包", "包", 0);
        long applyId = createApply(user, consumableId, 1, "S34 停用前提交");

        MvcResult disabled = mvc.perform(put("/api/v1/labs/" + labId + "/status")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, sysadmin.token))
                        .header("X-CSRF-Token", sysadmin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DISABLED\"}"))
                .andReturn();
        assertEquals(200, disabled.getResponse().getStatus(), disabled.getResponse().getContentAsString());

        assertEquals(409, postApply(user, consumableId, 1, "停用后提交", UUID.randomUUID().toString()).getResponse().getStatus(),
                "实验室停用后不能发起新申请");
        assertEquals(200, getRaw(user, "/api/v1/consumable-applications/" + applyId).getResponse().getStatus(), "历史单据仍可读");
    }
    // ---- 夹具 ----

    private long newConsumable(String code, String name, String spec, String unit, long threshold) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + name + "\",\"specification\":\"" + spec + "\","
                + "\"unit\":\"" + unit + "\",\"consumableCategoryId\":\"" + categoryId + "\","
                + "\"warningThreshold\":" + threshold + ",\"status\":\"ENABLED\"}";
        MvcResult result = mvc.perform(post("/api/v1/consumables")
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

    private void setConsumableStatus(long consumableId, String status) throws Exception {
        JsonNode current = getJson(admin, "/api/v1/consumables/" + consumableId);
        String body = "{\"name\":\"" + current.path("name").asText() + "\","
                + "\"specification\":\"" + current.path("specification").asText() + "\","
                + "\"unit\":\"" + current.path("unit").asText() + "\","
                + "\"consumableCategoryId\":\"" + current.path("consumableCategoryId").asText() + "\","
                + "\"warningThreshold\":" + current.path("warningThreshold").asLong() + ","
                + "\"status\":\"" + status + "\"}";
        MvcResult result = mvc.perform(put("/api/v1/consumables/" + consumableId)
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private long createApply(Login who, long consumableId, long quantity, String purpose) throws Exception {
        MvcResult result = postApply(who, consumableId, quantity, purpose, UUID.randomUUID().toString());
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asText());
    }

    private MvcResult postApply(Login who, long consumableId, long quantity, String purpose, String key) throws Exception {
        String body = "{\"consumableId\":\"" + consumableId + "\",\"quantity\":" + quantity + ",\"purpose\":\"" + purpose + "\"}";
        return postApplyRaw(who, body, key);
    }

    private MvcResult postApplyRaw(Login who, String body, String key) throws Exception {
        MockHttpServletRequestBuilder builder = post("/api/v1/consumable-applications")
                .header("Origin", ORIGIN)
                .cookie(new Cookie(AuthCookies.SESSION, who.token))
                .header("X-CSRF-Token", who.csrf)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (key != null) {
            builder.header("Idempotency-Key", key);
        }
        return mvc.perform(builder).andReturn();
    }

    private MvcResult review(Login who, long applyId, String decision, String opinion, String key) throws Exception {
        String body = "{\"decision\":\"" + decision + "\",\"opinion\":\"" + opinion + "\"}";
        return mvc.perform(post("/api/v1/consumable-applications/" + applyId + "/review")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", key)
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

    private long stock(long consumableId) {
        Long value = jdbc.queryForObject("SELECT stock FROM consumable WHERE id = ?", Long.class, consumableId);
        return value == null ? 0L : value;
    }

    private int recordCount(long consumableId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM stock_record WHERE consumable_id = ?", Integer.class, consumableId);
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, DISPLAY, null).id());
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
        assertTrue(!csrf.isBlank());
        return new Login(200, session.getValue(), csrf, username);
    }

    private record Login(int status, String token, String csrf, String username) {
    }
}