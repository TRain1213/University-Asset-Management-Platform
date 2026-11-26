package com.labasset.stock;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import jakarta.servlet.http.Cookie;
import java.util.UUID;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S38 本机真库核对：台账与库存差异提示（只提示、不改写）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不碰真库；显式执行：
 * {@code mvn -B test -Dtest=S38ReconciliationLocalCheck -Dsurefire.failIfNoSpecifiedTests=false}。
 *
 * <p>对应施工单自检：构造库存与净流水不一致时能提示，库存不被改写。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S38ReconciliationLocalCheck {

    private static final String PREFIX = "s38check.";
    private static final String CODE = "S38C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S38Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long labId;
    private long categoryId;
    private Login admin;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = 'DEMO-CON-CAT-01'", Long.class);
        admin = registerAs(PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", labId);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE sr FROM stock_record sr JOIN consumable c ON c.id = sr.consumable_id WHERE c.item_code LIKE ?",
                CODE + "%");
        jdbc.update("DELETE i FROM stock_in_order_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE ?",
                CODE + "%");
        jdbc.update("DELETE o FROM stock_in_order o WHERE o.posted_by IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN consumable c ON c.id = l.consumable_id WHERE c.item_code LIKE ?",
                CODE + "%");
        jdbc.update("DELETE FROM consumable WHERE item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
    }

    @Test
    void matchedWhenStockEqualsNetMovement() throws Exception {
        long id = newConsumable(CODE + "MATCH");
        inbound(id, 6);

        JsonNode row = rowOf(id);
        assertEquals(6, row.path("stock").asLong());
        assertEquals(6, row.path("ledgerNetChange").asLong(), "净变动是 SUM(delta)，不是流水条数");
        assertEquals(0, row.path("difference").asLong());
        assertTrue(row.path("matched").asBoolean());
        assertFalse(row.path("asOf").asText().isBlank(), "要带核对时刻");
    }

    @Test
    void mismatchIsReportedButStockIsNotRewritten() throws Exception {
        long id = newConsumable(CODE + "DIFF");
        inbound(id, 4);
        // 构造不一致：库存被外部改成 9，流水仍是 4 —— 只允许在测试夹具里这么造
        jdbc.update("UPDATE consumable SET stock = 9 WHERE id = ?", id);

        JsonNode row = rowOf(id);
        assertEquals(9, row.path("stock").asLong());
        assertEquals(4, row.path("ledgerNetChange").asLong());
        assertEquals(5, row.path("difference").asLong(), "difference = stock - net");
        assertFalse(row.path("matched").asBoolean());

        // 再读一次：库存没被核对改回去，流水也没多出一条
        JsonNode again = rowOf(id);
        assertEquals(9, again.path("stock").asLong(), "核对不改写库存");
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM stock_record sr JOIN consumable c ON c.id = sr.consumable_id WHERE c.item_code = ?",
                Integer.class, CODE + "DIFF"), "核对不写流水");
        assertFalse(again.path("matched").asBoolean());
    }

    @Test
    void matchedFilterSeparatesTheTwoGroups() throws Exception {
        long ok = newConsumable(CODE + "OK");
        long bad = newConsumable(CODE + "BAD");
        inbound(ok, 3);
        inbound(bad, 3);
        jdbc.update("UPDATE consumable SET stock = 8 WHERE id = ?", bad);

        JsonNode mismatched = getJson(admin, "/api/v1/stock-reconciliations", "matched", "false", "q", CODE);
        assertEquals(1, mismatched.path("total").asLong(), "只看不一致时只剩一条");
        assertEquals(CODE + "BAD", mismatched.path("items").get(0).path("code").asText());

        JsonNode matchedPage = getJson(admin, "/api/v1/stock-reconciliations", "matched", "true", "q", CODE);
        assertEquals(1, matchedPage.path("total").asLong());
        assertEquals(CODE + "OK", matchedPage.path("items").get(0).path("code").asText());

        JsonNode byId = getJson(admin, "/api/v1/stock-reconciliations", "consumableId", String.valueOf(bad));
        assertEquals(1, byId.path("total").asLong());
        assertEquals(422, getRaw(admin, "/api/v1/stock-reconciliations", "matched", "maybe").getResponse().getStatus(),
                "matched 只认 true/false");
    }

    @Test
    void roleScopeAndPaging() throws Exception {
        long id = newConsumable(CODE + "ROLE");
        inbound(id, 2);

        Login user = registerAs(PREFIX + "user" + UUID.randomUUID().toString().substring(0, 4), "USER", labId);
        assertEquals(403, getRaw(user, "/api/v1/stock-reconciliations").getResponse().getStatus(),
                "使用人员没有核对权限");

        Login sys = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals(200, getRaw(sys, "/api/v1/stock-reconciliations").getResponse().getStatus(),
                "系统管理员可读全量");

        JsonNode paged = getJson(admin, "/api/v1/stock-reconciliations", "size", "1", "q", CODE);
        assertEquals(1, paged.path("items").size());
        assertEquals(1, paged.path("total").asLong());
        assertEquals(422, getRaw(admin, "/api/v1/stock-reconciliations", "size", "101").getResponse().getStatus(),
                "size 超上限 422");
    }

    // ---- 夹具 ----

    private long newConsumable(String code) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"S38 核对品目\",\"specification\":\"S38 规格\","
                + "\"unit\":\"支\",\"consumableCategoryId\":\"" + categoryId + "\","
                + "\"warningThreshold\":0,\"status\":\"ENABLED\"}";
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

    private void inbound(long consumableId, long quantity) throws Exception {
        String body = "{\"source\":\"S38 采购\",\"items\":[{\"consumableId\":\"" + consumableId
                + "\",\"quantity\":" + quantity + "}]}";
        MvcResult result = mvc.perform(post("/api/v1/inbound-orders")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private JsonNode rowOf(long consumableId) throws Exception {
        JsonNode page = getJson(admin, "/api/v1/stock-reconciliations", "consumableId", String.valueOf(consumableId));
        assertEquals(1, page.path("total").asLong());
        return page.path("items").get(0);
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

    private Login registerAs(String username, String role, Long lab) throws Exception {
        long id = Long.parseLong(authService.register(username, PASSWORD, "S38 账号", null).id());
        jdbc.update("UPDATE sys_user SET role = ?, lab_id = ? WHERE id = ?", role, lab, id);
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
        return new Login(200, session.getValue(), data.path("csrfToken").asText());
    }

    private record Login(int status, String token, String csrf) {
    }
}