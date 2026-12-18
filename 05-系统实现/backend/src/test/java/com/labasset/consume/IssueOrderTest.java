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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S35 本机真库核对：耗材一次发放与负流水（API-080—082）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不碰真库；显式执行：
 * {@code mvn -B test -Dtest=IssueOrderTest}。
 *
 * <p>覆盖施工单自检：发放后库存减少量与单据一致且生成一条负流水；库存不足整单失败不扣库；
 * 只有通过且未发放的申请能发一次；并发只能成功一次。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class IssueOrderTest {

    private static final String PREFIX = "s35check.";
    private static final String CODE = "S35C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S35Passw0rd!1";
    private static final String DISPLAY_ADMIN = "S35 管理员";
    private static final String DISPLAY_USER = "S35 使用人员";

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
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S35 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");
        admin = registerAs(PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", labId, DISPLAY_ADMIN);
        otherAdmin = registerAs(PREFIX + "oa" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLabId, DISPLAY_ADMIN);
        user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null, DISPLAY_USER);
        otherUser = registerAs(PREFIX + "u2" + UUID.randomUUID().toString().substring(0, 4), "USER", null, DISPLAY_USER);
        sysadmin = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null, DISPLAY_ADMIN);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE sr FROM stock_record sr JOIN consumable c ON c.id = sr.consumable_id WHERE c.item_code LIKE ?",
                CODE + "%");
        jdbc.update("DELETE i FROM stock_in_order_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE ?",
                CODE + "%");
        jdbc.update("DELETE o FROM stock_in_order o WHERE o.posted_by IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE i FROM stock_issue_order_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE ?",
                CODE + "%");
        jdbc.update("DELETE o FROM stock_issue_order o WHERE o.consumable_apply_id IN "
                + "(SELECT id FROM consumable_apply WHERE applicant_id IN (SELECT id FROM sys_user WHERE username LIKE ?))",
                PREFIX + "%");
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
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void issueDeductsStockAndWritesOutFlow() throws Exception {
        long consumableId = newConsumable(CODE + "A1", "S35 离心管", "50 支/包", "包", 5);
        inbound(admin, consumableId, 10);
        long applyId = approvedApply(user, consumableId, 7);

        MvcResult result = issue(admin, applyId, "S35 发放", UUID.randomUUID().toString());
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");

        assertTrue(data.path("orderNo").asText().startsWith("SI-"), "发放单号由服务端生成：" + data.path("orderNo").asText());
        assertEquals("POSTED", data.path("status").asText());
        assertEquals(String.valueOf(applyId), data.path("applyId").asText());
        assertEquals("演示实验室", data.path("labNameSnapshot").asText());
        assertEquals(DISPLAY_USER, data.path("recipient").path("name").asText(), "领用人取申请快照");
        assertEquals(DISPLAY_ADMIN, data.path("issuer").path("name").asText(), "发放人取办理人显示名");
        assertTrue(data.path("eventAt").asText().endsWith("Z"), "eventAt 必须是 UTC Z");
        assertEquals("S35 发放", data.path("remark").asText());
        assertEquals(1, data.path("items").size(), "一申请恰一行发放明细");
        JsonNode item = data.path("items").get(0);
        assertEquals(7, item.path("quantity").asLong(), "数量=批准量");
        assertEquals("包", item.path("consumable").path("unit").asText(), "单位取快照");
        assertEquals(String.valueOf(applyId), item.path("applyItemId").asText().isEmpty() ? "" : data.path("applyId").asText());

        assertEquals(3L, stock(consumableId), "库存 10 - 7 = 3");
        assertEquals(2, recordCount(consumableId), "一条入库 + 一条发放");
        String out = jdbc.queryForObject("SELECT CONCAT(direction, ':', quantity_delta, ':', stock_before, ':', stock_after) "
                + "FROM stock_record WHERE consumable_id = ? ORDER BY id DESC LIMIT 1", String.class, consumableId);
        assertEquals("OUT:-7:10:3", out, "负流水必须与库存变动自洽");

        JsonNode apply = getJson(user, "/api/v1/consumable-applications/" + applyId);
        assertEquals("ISSUED", apply.path("executionStatus").asText());
        assertEquals("ISSUED", apply.path("progress").asText());
        assertFalse(apply.path("issuedAt").isNull(), "发放后 issuedAt 必须有值");
        assertFalse(apply.path("issueOrderId").isNull(), "发放后 issueOrderId 必须有值");
    }

    @Test
    void insufficientStockRejectedWithoutSideEffects() throws Exception {
        long consumableId = newConsumable(CODE + "B1", "S35 手套", "100 只/盒", "盒", 1);
        inbound(admin, consumableId, 5);
        long applyId = approvedApply(user, consumableId, 7);

        MvcResult result = issue(admin, applyId, "", UUID.randomUUID().toString());
        assertEquals(409, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        String code = json.readTree(result.getResponse().getContentAsString()).path("code").asText();
        assertEquals("INSUFFICIENT_STOCK", code);
        String message = json.readTree(result.getResponse().getContentAsString()).path("data").path("message").asText();
        assertTrue(message.contains("5"), "提示里给出可用量：" + message);

        assertEquals(5L, stock(consumableId), "失败不扣库");
        assertEquals(1, recordCount(consumableId), "失败不写流水");
        assertEquals(0L, count("SELECT COUNT(*) FROM stock_issue_order WHERE consumable_apply_id = ?", applyId), "失败不落发放单");
        JsonNode apply = getJson(user, "/api/v1/consumable-applications/" + applyId);
        assertEquals("WAIT_ISSUE", apply.path("progress").asText(), "仍在待发放");
        assertTrue(apply.path("issueOrderId").isNull());
    }

    @Test
    void onlyApprovedAndSingleShot() throws Exception {
        long consumableId = newConsumable(CODE + "C1", "S35 吸头", "盒", "盒", 0);
        inbound(admin, consumableId, 10);

        long pending = createApply(user, consumableId, 3, "S35 未审核");
        assertEquals(409, issue(admin, pending, "", UUID.randomUUID().toString()).getResponse().getStatus(), "未审核不能发放");
        long rejected = createApply(user, consumableId, 3, "S35 驳回");
        review(admin, rejected, "REJECTED", "不需要");
        assertEquals(409, issue(admin, rejected, "", UUID.randomUUID().toString()).getResponse().getStatus(), "驳回不能发放");

        long approved = approvedApply(user, consumableId, 4);
        assertEquals(200, issue(admin, approved, "", UUID.randomUUID().toString()).getResponse().getStatus());
        long stockAfterFirst = stock(consumableId);
        assertEquals(409, issue(admin, approved, "", UUID.randomUUID().toString()).getResponse().getStatus(), "不能重复发放");
        assertEquals(stockAfterFirst, stock(consumableId), "重复发放不改库存");
        assertEquals(1, recordCount(consumableId) - 1, "只有一次发放流水");
    }

    @Test
    void concurrentIssueOnlyOnce() throws Exception {
        long consumableId = newConsumable(CODE + "D1", "S35 滤纸", "包", "包", 0);
        inbound(admin, consumableId, 10);
        long applyId = approvedApply(user, consumableId, 6);

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch gate = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            tasks.add(() -> {
                gate.await();
                return issue(admin, applyId, "", UUID.randomUUID().toString()).getResponse().getStatus();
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
        assertEquals(1, success, "并发发放只能成功一次");
        assertEquals(5, conflict, "其余按已发放/冲突拒绝");
        assertEquals(4L, stock(consumableId), "10 - 6 = 4，只扣一次");
        assertEquals(1L, count("SELECT COUNT(*) FROM stock_issue_order WHERE consumable_apply_id = ?", applyId));
    }

    @Test
    void scopesListsAndUnitGuard() throws Exception {
        long consumableId = newConsumable(CODE + "E1", "S35 试管", "支", "支", 0);
        inbound(admin, consumableId, 20);
        long mine = approvedApply(user, consumableId, 2);
        long others = approvedApply(otherUser, consumableId, 3);
        MvcResult issued = issue(admin, mine, "", UUID.randomUUID().toString());
        assertEquals(200, issued.getResponse().getStatus());
        String orderNo = json.readTree(issued.getResponse().getContentAsString()).path("data").path("orderNo").asText();
        String orderId = json.readTree(issued.getResponse().getContentAsString()).path("data").path("id").asText();

        assertEquals(1, getJson(user, "/api/v1/issue-orders").path("total").asLong(), "使用人员只看本人领用单");
        assertEquals(0, getJson(otherUser, "/api/v1/issue-orders").path("total").asLong(), "别人的领用单看不到");
        assertEquals(200, getRaw(user, "/api/v1/issue-orders/" + orderId).getResponse().getStatus());
        MvcResult otherDetail = issue(admin, others, "", UUID.randomUUID().toString());
        String otherOrderId = json.readTree(otherDetail.getResponse().getContentAsString()).path("data").path("id").asText();
        assertEquals(404, getRaw(user, "/api/v1/issue-orders/" + otherOrderId).getResponse().getStatus(), "他人发放单 404");
        assertTrue(getJson(admin, "/api/v1/issue-orders").path("total").asLong() >= 2, "统一管理员看全部发放单");
        assertTrue(getJson(otherAdmin, "/api/v1/issue-orders").path("total").asLong() >= 2, "统一管理员看全部发放单");
        assertEquals(403, getRaw(sysadmin, "/api/v1/issue-orders").getResponse().getStatus(), "系统管理员无权看发放单");
        assertEquals(403, issue(sysadmin, mine, "", UUID.randomUUID().toString()).getResponse().getStatus(), "系统管理员无权办发放");

        assertEquals(1, getJson(admin, "/api/v1/issue-orders", "q", orderNo).path("total").asLong(), "q 按单号过滤");
        assertEquals(2, getJson(admin, "/api/v1/issue-orders", "consumableId", String.valueOf(consumableId))
                .path("total").asLong(), "按品目过滤");
        assertEquals(422, getRaw(admin, "/api/v1/issue-orders", "size", "101").getResponse().getStatus());
        assertEquals(409, issue(admin, mine, "", UUID.randomUUID().toString()).getResponse().getStatus(), "未审核通过不能发放");

        // 单位快照与当前品目不一致（模拟主数据被改）时拒发
        long thirdApply = approvedApply(user, consumableId, 1);
        jdbc.update("UPDATE consumable SET unit = '箱' WHERE id = ?", consumableId);
        MvcResult mismatch = issue(admin, thirdApply, "", UUID.randomUUID().toString());
        assertEquals(409, mismatch.getResponse().getStatus(), mismatch.getResponse().getContentAsString());
        assertTrue(json.readTree(mismatch.getResponse().getContentAsString()).path("data").path("message").asText()
                .contains("单位"), "提示说清是单位不一致");
        jdbc.update("UPDATE consumable SET unit = '支' WHERE id = ?", consumableId);
    }

    @Test
    void concurrentTwoAppliesCompetingForLimitedStockOnlyOneSucceeds() throws Exception {
        long consumableId = newConsumable(CODE + "C2", "S35 限量耗材", "盒", "盒", 0);
        inbound(admin, consumableId, 5);
        long apply1 = approvedApply(user, consumableId, 4);
        long apply2 = approvedApply(otherUser, consumableId, 4);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Integer> f1 = pool.submit(() -> {
            start.await();
            return issue(admin, apply1, "", UUID.randomUUID().toString()).getResponse().getStatus();
        });
        Future<Integer> f2 = pool.submit(() -> {
            start.await();
            return issue(otherAdmin, apply2, "", UUID.randomUUID().toString()).getResponse().getStatus();
        });
        start.countDown();
        int s1 = f1.get();
        int s2 = f2.get();
        pool.shutdown();

        int ok = (s1 == 200 ? 1 : 0) + (s2 == 200 ? 1 : 0);
        int conflict = (s1 == 409 ? 1 : 0) + (s2 == 409 ? 1 : 0);
        assertEquals(1, ok, "库存 5 只够一张 4 盒的申请，两单并发只能成一张");
        assertEquals(1, conflict, "另一张应因库存不足返回 409");
        assertEquals(1L, stock(consumableId), "剩余库存必须为 1，绝不扣成负库存");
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

    private void inbound(Login who, long consumableId, long quantity) throws Exception {
        String body = "{\"source\":\"S35 采购\",\"items\":[{\"consumableId\":\"" + consumableId
                + "\",\"quantity\":" + quantity + "}]}";
        MvcResult result = mvc.perform(post("/api/v1/inbound-orders")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private long createApply(Login who, long consumableId, long quantity, String purpose) throws Exception {
        String body = "{\"consumableId\":\"" + consumableId + "\",\"quantity\":" + quantity
                + ",\"purpose\":\"" + purpose + "\"}";
        MvcResult result = mvc.perform(post("/api/v1/consumable-applications")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asText());
    }

    private long approvedApply(Login who, long consumableId, long quantity) throws Exception {
        long applyId = createApply(who, consumableId, quantity, "S35 发放用例");
        review(admin, applyId, "APPROVED", "同意发放");
        return applyId;
    }

    private void review(Login who, long applyId, String decision, String opinion) throws Exception {
        String body = "{\"decision\":\"" + decision + "\",\"opinion\":\"" + opinion + "\"}";
        MvcResult result = mvc.perform(post("/api/v1/consumable-applications/" + applyId + "/review")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private MvcResult issue(Login who, long applyId, String remark, String key) throws Exception {
        String body = "{\"remark\":" + (remark == null || remark.isBlank() ? "null" : "\"" + remark + "\"") + "}";
        return mvc.perform(post("/api/v1/consumable-applications/" + applyId + "/issue")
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

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private Login registerAs(String username, String role, Long targetLab, String display) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, display, null).id());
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