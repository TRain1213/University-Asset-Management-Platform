package com.labasset.inbound;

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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S33 本机真库核对：入库与库存流水（API-073—075）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不碰真库；显式执行：
 * {@code mvn -B test -Dtest=S33InboundLocalCheck}。
 *
 * <p>覆盖施工单自检四句：库存增加量与单据一致且生成一条流水；重复提交只增加一次；
 * 事务失败整体回滚不出现「有库存无流水」；入库单可按单号与日期查到。
 * 另加：不同有效并发入库都可成功、角色与实验室范围、单位快照不随主数据改名变。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S33InboundLocalCheck {

    private static final String PREFIX = "s33check.";
    private static final String CODE = "S33C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S33Passw0rd!1";
    private static final long MAX_SAFE_STOCK = 9_007_199_254_740_991L;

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
    private Login sysadmin;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = 'DEMO-CON-CAT-01'", Long.class);
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S33 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");
        admin = registerAs(PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", labId);
        otherAdmin = registerAs(PREFIX + "oa" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLabId);
        user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        sysadmin = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE sr FROM stock_record sr JOIN consumable c ON c.id = sr.consumable_id WHERE c.item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM stock_in_order_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE o FROM stock_in_order o WHERE o.posted_by IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN consumable c ON c.id = l.consumable_id WHERE c.item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM consumable WHERE item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void createPostsOrderItemStockAndRecord() throws Exception {
        long consumableId = newConsumable(admin, CODE + "I1", "S33 移液枪头", "1000 支/盒", "支", 3);

        MvcResult result = postInbound(admin, "S33 采购到货", 10, consumableId, UUID.randomUUID().toString());
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        long orderId = Long.parseLong(data.path("id").asText());

        assertTrue(data.path("orderNo").asText().startsWith("RK-"), "单号由服务端生成：" + data.path("orderNo").asText());
        assertEquals("POSTED", data.path("status").asText());
        assertEquals("S33 采购到货", data.path("source").asText());
        assertEquals("S33 备注", data.path("remark").asText());
        assertEquals(String.valueOf(labId), data.path("labId").asText());
        assertEquals("演示实验室", data.path("labNameSnapshot").asText());
        assertTrue(data.path("eventAt").asText().endsWith("Z"), "eventAt 必须是 UTC Z：" + data.path("eventAt").asText());
        assertEquals("S33 账号", data.path("operator").path("name").asText(), "operator 取办理人显示名");
        assertEquals(1, data.path("items").size(), "本版恰一行明细");
        JsonNode item = data.path("items").get(0);
        assertEquals(10, item.path("quantity").asLong());
        assertEquals("支", item.path("consumable").path("unit").asText(), "单位取品目快照，不接受客户端传");
        assertEquals(CODE + "I1", item.path("consumable").path("code").asText());

        // 库存、流水、单据三方一致
        assertEquals(10, stock(consumableId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM stock_record WHERE consumable_id = ?", Integer.class, consumableId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM stock_in_order WHERE id = ?", Integer.class, orderId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM stock_in_order_item WHERE stock_in_order_id = ?", Integer.class, orderId));
        assertEquals("IN", jdbc.queryForObject("SELECT direction FROM stock_record WHERE consumable_id = ?", String.class, consumableId));
        assertEquals(10L, jdbc.queryForObject("SELECT quantity_delta FROM stock_record WHERE consumable_id = ?", Long.class, consumableId));
        assertEquals(0L, jdbc.queryForObject("SELECT stock_before FROM stock_record WHERE consumable_id = ?", Long.class, consumableId));
        assertEquals(10L, jdbc.queryForObject("SELECT stock_after FROM stock_record WHERE consumable_id = ?", Long.class, consumableId));
        assertEquals(10L, sumDelta(consumableId), "SUM(quantity_delta) 必须等于当前库存");
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM biz_log WHERE action = 'INBOUND_ORDER_POSTED' AND object_id = ?", Integer.class, orderId));

        // 详情与列表可按单号查到
        JsonNode detail = getJson(admin, "/api/v1/inbound-orders/" + orderId);
        assertEquals(data.path("orderNo").asText(), detail.path("orderNo").asText());
        JsonNode page = getJson(admin, "/api/v1/inbound-orders?q=" + data.path("orderNo").asText());
        assertEquals(1, page.path("total").asLong(), "按单号查询应命中 1 条");
        assertEquals(CODE + "I1", page.path("items").get(0).path("items").get(0).path("consumable").path("code").asText());
    }

    @Test
    void sameIdempotencyKeyPostsOnlyOnce() throws Exception {
        long consumableId = newConsumable(admin, CODE + "D1", "S33 重复提交", "通用", "支", 0);
        String key = UUID.randomUUID().toString();

        MvcResult first = postInbound(admin, "S33 重复", 10, consumableId, key);
        assertEquals(200, first.getResponse().getStatus());
        MvcResult replay = postInbound(admin, "S33 重复", 10, consumableId, key);
        assertEquals(200, replay.getResponse().getStatus(), "同键同载荷应回放而不是重复入库");
        assertEquals("true", String.valueOf(replay.getResponse().getHeader("Idempotent-Replayed")));
        assertEquals(json.readTree(first.getResponse().getContentAsString()).path("data").path("id").asText(),
                json.readTree(replay.getResponse().getContentAsString()).path("data").path("id").asText(),
                "回放必须返回同一个单");

        assertEquals(10, stock(consumableId), "重复提交只增加一次");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM stock_record WHERE consumable_id = ?", Integer.class, consumableId));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM stock_in_order_item WHERE consumable_id = ?", Integer.class, consumableId));
    }

    @Test
    void failedInboundLeavesNoStockNorRecord() throws Exception {
        long consumableId = newConsumable(admin, CODE + "F1", "S33 回滚", "通用", "支", 0);
        jdbc.update("UPDATE consumable SET enabled = 0 WHERE id = ?", consumableId);
        MvcResult disabled = postInbound(admin, "S33 停用品目", 10, consumableId, UUID.randomUUID().toString());
        assertEquals(409, disabled.getResponse().getStatus());
        assertEquals("STATE_CONFLICT", json.readTree(disabled.getResponse().getContentAsString()).path("code").asText());
        assertEquals(0, stock(consumableId));
        assertEquals(0, recordCount(consumableId), "被拒的入库不能留流水");

        jdbc.update("UPDATE consumable SET enabled = 1, stock = ? WHERE id = ?", MAX_SAFE_STOCK - 5, consumableId);
        MvcResult overflow = postInbound(admin, "S33 溢出", 10, consumableId, UUID.randomUUID().toString());
        assertEquals(409, overflow.getResponse().getStatus());
        assertEquals("QUANTITY_OVERFLOW",
                json.readTree(overflow.getResponse().getContentAsString()).path("code").asText());
        assertEquals(MAX_SAFE_STOCK - 5, stock(consumableId), "溢出被拒后库存原样");
        assertEquals(0, recordCount(consumableId));

        jdbc.update("UPDATE consumable SET stock = 0 WHERE id = ?", consumableId);
        assertEquals(404, postInbound(admin, "S33 不存在", 10, 99999999L, UUID.randomUUID().toString())
                .getResponse().getStatus());
        assertEquals(422, postInbound(admin, "S33 零数量", 0, consumableId, UUID.randomUUID().toString())
                .getResponse().getStatus());
        assertEquals(422, postTwoItems(admin, consumableId).getResponse().getStatus(), "本版恰一行明细");
        assertEquals(422, postInbound(admin, "", 10, consumableId, UUID.randomUUID().toString())
                .getResponse().getStatus(), "来源必填");
    }

    @Test
    void concurrentInboundsAllSucceed() throws Exception {
        long consumableId = newConsumable(admin, CODE + "C1", "S33 并发", "通用", "瓶", 0);
        postInbound(admin, "S33 并发基线", 10, consumableId, UUID.randomUUID().toString());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<MvcResult>> jobs = new ArrayList<>();
        for (long qty : new long[]{5L, 7L}) {
            final long amount = qty;
            jobs.add(() -> {
                start.await();
                return postInbound(admin, "S33 并发入库", amount, consumableId, UUID.randomUUID().toString());
            });
        }
        List<Future<MvcResult>> futures = new ArrayList<>();
        for (Callable<MvcResult> job : jobs) {
            futures.add(pool.submit(job));
        }
        start.countDown();
        for (Future<MvcResult> future : futures) {
            MvcResult result = future.get();
            assertEquals(200, result.getResponse().getStatus(), "不同有效入库应都能成功：" + result.getResponse().getContentAsString());
        }
        pool.shutdown();

        assertEquals(22, stock(consumableId), "10 + 5 + 7：并发入库各自串式累加");
        assertEquals(3, recordCount(consumableId));
        assertEquals(22L, sumDelta(consumableId), "流水净变动必须等于库存");
        assertEquals(22L, jdbc.queryForObject(
                "SELECT SUM(quantity) FROM stock_in_order_item WHERE consumable_id = ?", Long.class, consumableId));
    }

    @Test
    void roleAndLabScopeRules() throws Exception {
        long consumableId = newConsumable(admin, CODE + "R1", "S33 范围", "通用", "支", 0);
        long orderId = Long.parseLong(json.readTree(postInbound(admin, "S33 范围入库", 4, consumableId,
                UUID.randomUUID().toString()).getResponse().getContentAsString()).path("data").path("id").asText());

        assertEquals(403, postInbound(user, "S33 使用人员", 1, consumableId, UUID.randomUUID().toString())
                .getResponse().getStatus(), "使用人员不能登记入库");
        assertEquals(403, getRaw(user, "/api/v1/inbound-orders").getResponse().getStatus(), "使用人员不能读入库单");
        assertEquals(200, getRaw(sysadmin, "/api/v1/inbound-orders").getResponse().getStatus(), "系统管理员可读");
        assertEquals(403, postInbound(sysadmin, "S33 只读", 1, consumableId, UUID.randomUUID().toString())
                .getResponse().getStatus(), "系统管理员只读");

        assertEquals(404, getRaw(otherAdmin, "/api/v1/inbound-orders/" + orderId).getResponse().getStatus(),
                "别实验室的资产管理员看不到这张单");
        assertEquals(404, getRaw(otherAdmin, "/api/v1/inbound-orders?labId=" + labId).getResponse().getStatus(),
                "用 labId 指定别人的实验室应 404");

        long foreignConsumable = newConsumable(otherAdmin, CODE + "R2", "S33 别处品目", "通用", "支", 0);
        assertEquals(404, postInbound(admin, "S33 跨实验室", 1, foreignConsumable, UUID.randomUUID().toString())
                .getResponse().getStatus(), "不能给别实验室的品目入库");

        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        MvcResult disabledLab = postInbound(admin, "S33 停用实验室", 1, consumableId, UUID.randomUUID().toString());
        assertEquals(409, disabledLab.getResponse().getStatus(), "实验室停用后不能发起新入库");
        jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
    }

    @Test
    void listFiltersAndPaging() throws Exception {
        long consumableId = newConsumable(admin, CODE + "L1", "S33 列表", "通用", "盒", 0);
        // 共享测试库里可能有别的用例留下的入库单，先用基线差值判断，避免连带。
        long before = getJson(admin, "/api/v1/inbound-orders").path("total").asLong();
        String no1 = postOrderNo(admin, "S33 列表一", 1, consumableId);
        String no2 = postOrderNo(admin, "S33 列表二", 2, consumableId);

        JsonNode page1 = getJson(admin, "/api/v1/inbound-orders?page=1&size=1");
        assertEquals(before + 2, page1.path("total").asLong());
        assertEquals(before + 2, page1.path("totalPages").asLong(), "size=1 时 totalPages 等于 total");
        assertEquals(1, page1.path("items").size());
        assertEquals(no2, page1.path("items").get(0).path("orderNo").asText(), "固定 postedAt DESC, id DESC");

        JsonNode page2 = getJson(admin, "/api/v1/inbound-orders?page=2&size=1");
        assertEquals(no1, page2.path("items").get(0).path("orderNo").asText());

        JsonNode empty = getJson(admin, "/api/v1/inbound-orders?q=NOPE-" + UUID.randomUUID());
        assertEquals(0, empty.path("total").asLong());
        assertEquals(0, empty.path("items").size());
        JsonNode clamped = getJson(admin, "/api/v1/inbound-orders?size=101&page=1");
        assertEquals(100, clamped.path("size").asLong(), "size 上限夹到 100");
        assertEquals(before + 2, clamped.path("total").asLong(), "夹取不改总数");
    }

    @Test
    void stockRecordsListShowsInboundFlow() throws Exception {
        long consumableId = newConsumable(admin, CODE + "S1", "S33 流水", "50 只/盒", "只", 0);
        postInbound(admin, "S33 流水入库", 6, consumableId, UUID.randomUUID().toString());

        String from = "2020-01-01T00:00:00Z";
        String to = "2099-01-01T00:00:00Z";
        JsonNode page = getJson(admin, "/api/v1/stock-records", "startAt", from, "endAt", to, "q", CODE + "S1");
        assertEquals(1, page.path("total").asLong(), "按快照物料编号能查到这条入库流水");
        JsonNode record = page.path("items").get(0);
        assertEquals("IN", record.path("direction").asText());
        assertEquals(6, record.path("quantityDelta").asLong());
        assertEquals(0, record.path("stockBefore").asLong());
        assertEquals(6, record.path("stockAfter").asLong());
        assertEquals(record.path("stockAfter").asLong(),
                record.path("stockBefore").asLong() + record.path("quantityDelta").asLong(),
                "stockAfter = stockBefore + quantityDelta");
        assertEquals("只", record.path("consumable").path("unit").asText());
        assertEquals(CODE + "S1", record.path("consumable").path("code").asText());
        assertTrue(record.path("issueItemId").isNull(), "入库流水没有发放明细");
        assertTrue(record.path("inboundItemId").asText().matches("[1-9][0-9]*"));
        assertEquals("S33 账号", record.path("operator").path("name").asText());
        assertTrue(record.path("eventAt").asText().endsWith("Z"));

        JsonNode outOnly = getJson(admin, "/api/v1/stock-records", "startAt", from, "endAt", to,
                "direction", "OUT", "q", CODE + "S1");
        assertEquals(0, outOnly.path("total").asLong(), "该品目的入库流水不带 OUT 方向");

        assertEquals(400, getRaw(admin, "/api/v1/stock-records", "startAt", from).getResponse().getStatus(),
                "时间区间必须成对");
        assertEquals(422, getRaw(admin, "/api/v1/stock-records", "startAt", to, "endAt", from)
                .getResponse().getStatus(), "startAt 必须早于 endAt");
        assertEquals(403, getRaw(user, "/api/v1/stock-records", "startAt", from, "endAt", to)
                .getResponse().getStatus(), "使用人员不查全量流水");
    }
    // ---- 夹具 ----

    private long newConsumable(Login who, String code, String name, String spec, String unit, long threshold) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + name + "\",\"specification\":\"" + spec + "\","
                + "\"unit\":\"" + unit + "\",\"consumableCategoryId\":\"" + categoryId + "\","
                + "\"warningThreshold\":" + threshold + ",\"status\":\"ENABLED\"}";
        MvcResult result = mvc.perform(post("/api/v1/consumables")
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

    private MvcResult postInbound(Login who, String source, long quantity, long consumableId, String key) throws Exception {
        String body = "{\"source\":\"" + source + "\",\"remark\":\"S33 备注\","
                + "\"items\":[{\"consumableId\":\"" + consumableId + "\",\"quantity\":" + quantity + "}]}";
        return mvc.perform(post("/api/v1/inbound-orders")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult postTwoItems(Login who, long consumableId) throws Exception {
        String body = "{\"source\":\"S33 两行\",\"items\":["
                + "{\"consumableId\":\"" + consumableId + "\",\"quantity\":1},"
                + "{\"consumableId\":\"" + consumableId + "\",\"quantity\":1}]}";
        return mvc.perform(post("/api/v1/inbound-orders")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private String postOrderNo(Login who, String source, long quantity, long consumableId) throws Exception {
        MvcResult result = postInbound(who, source, quantity, consumableId, UUID.randomUUID().toString());
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("orderNo").asText();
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
        return jdbc.queryForObject("SELECT stock FROM consumable WHERE id = ?", Long.class, consumableId);
    }

    private int recordCount(long consumableId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM stock_record WHERE consumable_id = ?", Integer.class, consumableId);
    }

    private long sumDelta(long consumableId) {
        Long sum = jdbc.queryForObject("SELECT COALESCE(SUM(quantity_delta), 0) FROM stock_record WHERE consumable_id = ?",
                Long.class, consumableId);
        return sum == null ? 0L : sum;
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S33 账号", null).id());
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