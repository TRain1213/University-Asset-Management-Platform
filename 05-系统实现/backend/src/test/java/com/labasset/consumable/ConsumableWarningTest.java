package com.labasset.consumable;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S36 本机真库核对：阈值预警的判定与边界（R14）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不碰真库；显式执行：
 * {@code mvn -B test -Dtest=ConsumableWarningTest -Dsurefire.failIfNoSpecifiedTests=false}。
 *
 * <p>覆盖施工单自检：低于阈值才预警；相等不预警；阈值 0 不预警；正常写入不接受空阈值
 * （现存结构 `warning_threshold` 是 NOT NULL DEFAULT 0，空值只能是历史异常数据，读侧按不预警容错）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ConsumableWarningTest {

    private static final String PREFIX = "s36check.";
    private static final String CODE = "S36C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S36Passw0rd!1";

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
        admin = registerAs(PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4));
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
    void belowEqualAboveBoundaries() throws Exception {
        // 阈值 10：库存 5 预警、库存 10 不预警、库存 11 不预警
        long low = newConsumable(CODE + "LOW", "S36 低频", 10);
        long equal = newConsumable(CODE + "EQ", "S36 等值", 10);
        long above = newConsumable(CODE + "HI", "S36 高于", 10);
        inbound(low, 5);
        inbound(equal, 10);
        inbound(above, 11);

        assertEquals("LOW", stateOf(low), "低于阈值必须预警");
        assertEquals("NORMAL", stateOf(equal), "等于阈值不预警（施工单自检口径）");
        assertEquals("NORMAL", stateOf(above), "高于阈值不预警");
    }

    @Test
    void zeroThresholdNeverWarns() throws Exception {
        long zeroZero = newConsumable(CODE + "Z0", "S36 零库存零阈值", 0);
        long zeroOne = newConsumable(CODE + "Z1", "S36 零库存有阈值", 1);

        assertEquals("NORMAL", stateOf(zeroZero), "阈值 0 表示不预警，即使库存也是 0");
        assertEquals("LOW", stateOf(zeroOne), "阈值 1、库存 0 仍是低于阈值");
    }

    @Test
    void warningFilterMatchesState() throws Exception {
        long low = newConsumable(CODE + "FL", "S36 筛选低频", 10);
        long normal = newConsumable(CODE + "FN", "S36 筛选正常", 10);
        inbound(low, 3);
        inbound(normal, 10);

        JsonNode lowPage = getJson(admin, "/api/v1/consumables", "q", CODE + "F", "warningState", "LOW");
        assertEquals(1, lowPage.path("total").asLong(), "只看预警时只返回低于阈值的品目");
        assertEquals(CODE + "FL", lowPage.path("items").get(0).path("code").asText());
        assertEquals("LOW", lowPage.path("items").get(0).path("warningState").asText());

        JsonNode normalPage = getJson(admin, "/api/v1/consumables", "q", CODE + "F", "warningState", "NORMAL");
        assertEquals(1, normalPage.path("total").asLong(), "正常态不含预警项");
        assertEquals(CODE + "FN", normalPage.path("items").get(0).path("code").asText());

        assertEquals(422, getRaw(admin, "/api/v1/consumables", "warningState", "ALERT").getResponse().getStatus(),
                "未知预警态是参数错误");
    }

    @Test
    void thresholdCannotBeNullOrNegative() throws Exception {
        long id = newConsumable(CODE + "N1", "S36 空阈值", 5);

        // 正常写入不接受空值：API 必填
        assertEquals(422, postConsumable(CODE + "N2", null).getResponse().getStatus(), "API 不接受空阈值");
        assertEquals(422, postConsumable(CODE + "N3", -1L).getResponse().getStatus(), "API 不接受负阈值");

        // 结构兜底：列是 NOT NULL，历史异常数据无法通过正常路径产生
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE consumable SET warning_threshold = NULL WHERE id = ?", id),
                "warning_threshold 受 NOT NULL 保护");

        JsonNode row = getJson(admin, "/api/v1/consumables/" + id);
        assertEquals(5, row.path("warningThreshold").asLong());
        assertNotNull(row.path("warningState").asText(), "读侧总要给出 LOW/NORMAL 之一");
    }

    // ---- 夹具 ----

    private long newConsumable(String code, String name, long threshold) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + name + "\",\"specification\":\"S36 规格\","
                + "\"unit\":\"支\",\"consumableCategoryId\":\"" + categoryId + "\","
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

    private MvcResult postConsumable(String code, Long threshold) throws Exception {
        String thresholdJson = threshold == null ? "null" : String.valueOf(threshold);
        String body = "{\"code\":\"" + code + "\",\"name\":\"S36 空阈值用例\",\"specification\":\"S36 规格\","
                + "\"unit\":\"支\",\"consumableCategoryId\":\"" + categoryId + "\","
                + "\"warningThreshold\":" + thresholdJson + ",\"status\":\"ENABLED\"}";
        return mvc.perform(post("/api/v1/consumables")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, admin.token))
                        .header("X-CSRF-Token", admin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private void inbound(long consumableId, long quantity) throws Exception {
        String body = "{\"source\":\"S36 采购\",\"items\":[{\"consumableId\":\"" + consumableId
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

    private String stateOf(long consumableId) throws Exception {
        return getJson(admin, "/api/v1/consumables/" + consumableId).path("warningState").asText();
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

    private Login registerAs(String username) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S36 账号", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, id);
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
        assertTrue(!csrf.isBlank());
        return new Login(200, session.getValue(), csrf);
    }

    private record Login(int status, String token, String csrf) {
    }
}