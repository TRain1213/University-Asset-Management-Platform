package com.labasset.catalog;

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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S16 分类与型号核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的是「三套各自独立」这句话不是摆设：
 * <ul>
 *   <li>设备类别与耗材类别是两张表、两组端点，同一个编码在两边可以各存一份；</li>
 *   <li>型号挂在设备类别下，类别停用后型号从下拉里消失（join 条件真的生效）；</li>
 *   <li>被引用的类别与型号删不掉，只能停用。</li>
 * </ul>
 * 全部临时数据用 `S16C-` / `s16check.` 前缀，结束按前缀清干净。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class CatalogTest {

    private static final String PREFIX = "s16check.";
    private static final String CODE = "S16C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S16Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private String adminToken;
    private String adminCsrf;
    private long labId;

    @BeforeEach
    void setUp() throws Exception {
        String admin = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        long adminId = Long.valueOf(authService.register(admin, PASSWORD, "S16 管理员", null).id());
        // 分类维护只给资产管理员：本类的「主操作人」就造一个资产管理员
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = "
                + "(SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01') WHERE id = ?", adminId);
        Login login = login(admin, PASSWORD);
        assertEquals(200, login.status);
        adminToken = login.token;
        adminCsrf = login.csrf;
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_category WHERE category_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_consumable_category WHERE category_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
    }

    @Test
    void deviceCategoryCrudAndUniqueness() throws Exception {
        String body = "{\"code\":\"" + CODE + "DEV1\",\"name\":\"S16 设备类别甲\",\"remark\":\"说明\"}";
        MvcResult created = postJson("/api/v1/device-categories", body);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        JsonNode data = json.readTree(created.getResponse().getContentAsString()).path("data");
        long id = data.path("id").asLong();
        assertEquals(CODE + "DEV1", data.path("code").asText());
        assertEquals("ENABLED", data.path("status").asText());
        assertTrue(data.path("createdAt").asText().endsWith("Z"));

        // 编码重复、名称重复分别被拒
        assertEquals("DUPLICATE_IDENTIFIER",
                code(postJson("/api/v1/device-categories", "{\"code\":\"" + CODE + "DEV1\",\"name\":\"另一个名字\"}")));
        assertEquals("DUPLICATE_IDENTIFIER",
                code(postJson("/api/v1/device-categories", "{\"code\":\"" + CODE + "DEV9\",\"name\":\"S16 设备类别甲\"}")));

        // 改名生效，编码不变；省略 remark 即清空
        MvcResult updated = putJson("/api/v1/device-categories/" + id, "{\"name\":\"S16 设备类别甲（改名）\"}");
        JsonNode after = json.readTree(updated.getResponse().getContentAsString()).path("data");
        assertEquals("S16 设备类别甲（改名）", after.path("name").asText());
        assertEquals(CODE + "DEV1", after.path("code").asText());
        assertTrue(after.path("remark").isNull());

        // 编码非法 422
        MvcResult badCode = mvc.perform(post("/api/v1/device-categories")
                        .header("Origin", ORIGIN).header("X-CSRF-Token", adminCsrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"S16 C!\",\"name\":\"非法编码\"}"))
                .andReturn();
        assertEquals(422, badCode.getResponse().getStatus());

        // 停用后从下拉消失，再启用回来
        assertTrue(optionNames("/api/v1/device-categories/options").contains("S16 设备类别甲（改名）"));
        MvcResult disabled = putJson("/api/v1/device-categories/" + id + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals("DISABLED", json.readTree(disabled.getResponse().getContentAsString()).path("data").path("status").asText());
        assertTrue(!optionNames("/api/v1/device-categories/options").contains("S16 设备类别甲（改名）"));
        assertEquals(200, putJson("/api/v1/device-categories/" + id + "/status", "{\"status\":\"DISABLED\"}").getResponse().getStatus());

        // 无引用可删
        assertEquals(200, deleteJson("/api/v1/device-categories/" + id).getResponse().getStatus());
        assertEquals(404, getJson("/api/v1/device-categories/" + id).getResponse().getStatus());
    }

    @Test
    void twoCategoryFamiliesAreIndependent() throws Exception {
        String code = CODE + "SAME1";
        assertEquals(200, postJson("/api/v1/device-categories",
                "{\"code\":\"" + code + "\",\"name\":\"S16 同名类别\"}").getResponse().getStatus());
        // 同一个编码/名称在耗材侧面能再建一份：真正的两套
        MvcResult consumable = postJson("/api/v1/consumable-categories",
                "{\"code\":\"" + code + "\",\"name\":\"S16 同名类别\"}");
        assertEquals(200, consumable.getResponse().getStatus(), consumable.getResponse().getContentAsString());
        // 耗材侧内部仍然唯一
        assertEquals("DUPLICATE_IDENTIFIER", code(postJson("/api/v1/consumable-categories",
                "{\"code\":\"" + code + "\",\"name\":\"S16 另一个耗材名\"}")));
        // 两边的列表互不串味
        assertTrue(listCodes("/api/v1/device-categories", code).contains(code));
        assertTrue(listCodes("/api/v1/consumable-categories", code).contains(code));
        assertEquals(1, listCodes("/api/v1/device-categories", code).size());
        assertEquals(1, listCodes("/api/v1/consumable-categories", code).size());
    }

    @Test
    void modelNeedsEnabledCategory() throws Exception {
        long category = createCategory(CODE + "DEV2", "S16 型号类别");

        // 类别不存在
        assertEquals("INVALID_REFERENCE", code(postJson("/api/v1/device-models",
                "{\"code\":\"" + CODE + "M1\",\"deviceCategoryId\":\"999999\",\"name\":\"型号甲\"}")));

        // 正常创建
        MvcResult created = postJson("/api/v1/device-models",
                "{\"code\":\"" + CODE + "M1\",\"deviceCategoryId\":\"" + category
                        + "\",\"name\":\"型号甲\",\"manufacturer\":\"某厂\",\"specification\":\"规格 A\"}");
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        JsonNode data = json.readTree(created.getResponse().getContentAsString()).path("data");
        long modelId = data.path("id").asLong();
        assertEquals(String.valueOf(category), data.path("deviceCategoryId").asText());
        assertEquals("型号甲", data.path("name").asText());
        assertEquals("ENABLED", data.path("status").asText());

        // 型号编码重复
        assertEquals("DUPLICATE_IDENTIFIER", code(postJson("/api/v1/device-models",
                "{\"code\":\"" + CODE + "M1\",\"deviceCategoryId\":\"" + category + "\",\"name\":\"型号乙\"}")));

        // 类别停用后不能再挂型号
        putJson("/api/v1/device-categories/" + category + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals("VALIDATION_FAILED", code(postJson("/api/v1/device-models",
                "{\"code\":\"" + CODE + "M2\",\"deviceCategoryId\":\"" + category + "\",\"name\":\"型号丙\"}")));
        // 改型号换到停用类别同样被拒
        assertEquals("VALIDATION_FAILED", code(putJson("/api/v1/device-models/" + modelId,
                "{\"deviceCategoryId\":\"" + category + "\",\"name\":\"型号甲\"}")));
        // 改型号到启用类别是允许的
        long other = createCategory(CODE + "DEV3", "S16 另一类别");
        MvcResult moved = putJson("/api/v1/device-models/" + modelId,
                "{\"deviceCategoryId\":\"" + other + "\",\"name\":\"型号甲（换类别）\"}");
        assertEquals(String.valueOf(other),
                json.readTree(moved.getResponse().getContentAsString()).path("data").path("deviceCategoryId").asText());
    }

    @Test
    void modelOptionsFollowCategoryStatus() throws Exception {
        long category = createCategory(CODE + "DEV4", "S16 下拉类别");
        long modelId = createModel(CODE + "M3", category, "型号在下拉里");

        assertTrue(optionIds("/api/v1/device-models/options").contains(String.valueOf(modelId)));
        JsonNode option = optionById("/api/v1/device-models/options", modelId);
        assertNotNull(option, "型号应在下拉里");
        assertEquals(String.valueOf(category), option.path("deviceCategoryId").asText());

        putJson("/api/v1/device-categories/" + category + "/status", "{\"status\":\"DISABLED\"}");
        assertTrue(!optionIds("/api/v1/device-models/options").contains(String.valueOf(modelId)),
                "类别停用后型号必须从下拉里消失");

        putJson("/api/v1/device-categories/" + category + "/status", "{\"status\":\"ENABLED\"}");
        assertTrue(optionIds("/api/v1/device-models/options").contains(String.valueOf(modelId)));
    }

    @Test
    void referencedItemsCannotBeDeleted() throws Exception {
        long category = createCategory(CODE + "DEV5", "S16 引用保护类别");
        long modelId = createModel(CODE + "M4", category, "被引用的型号");

        // 类别下面挂着型号 → 删不了
        assertEquals("REFERENCE_EXISTS", code(deleteJson("/api/v1/device-categories/" + category)));

        // 型号被设备引用 → 删不了
        jdbc.update("INSERT INTO asset_device (asset_no, name, lab_id, device_model_id, restrict_flag, created_by) "
                        + "VALUES (?, 'S16 测试设备', ?, ?, 0, (SELECT id FROM sys_user WHERE username LIKE 's16check.admin%' LIMIT 1))",
                CODE + "A1", labId, modelId);
        assertEquals("REFERENCE_EXISTS", code(deleteJson("/api/v1/device-models/" + modelId)));

        // 把设备删掉后型号可删；型号删掉后类别可删
        jdbc.update("DELETE FROM asset_device WHERE asset_no = ?", CODE + "A1");
        assertEquals(200, deleteJson("/api/v1/device-models/" + modelId).getResponse().getStatus());
        assertEquals(200, deleteJson("/api/v1/device-categories/" + category).getResponse().getStatus());
    }

    @Test
    void roleRulesMatchContract() throws Exception {
        // 使用人员：列表 403，options 200
        String user = PREFIX + "plain" + UUID.randomUUID().toString().substring(0, 4);
        authService.register(user, PASSWORD, "S16 使用人员", null);
        Login plain = login(user, PASSWORD);
        assertEquals(403, mvc.perform(get("/api/v1/device-categories")
                .cookie(new Cookie(AuthCookies.SESSION, plain.token))).andReturn().getResponse().getStatus());
        assertEquals(200, mvc.perform(get("/api/v1/device-categories/options")
                .cookie(new Cookie(AuthCookies.SESSION, plain.token))).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(post("/api/v1/device-models")
                        .header("Origin", ORIGIN).header("X-CSRF-Token", plain.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, plain.token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + CODE + "MX\",\"deviceCategoryId\":\"1\",\"name\":\"x\"}"))
                .andReturn().getResponse().getStatus());

        // 系统管理员：不参与设备/耗材分类管理（GET/POST 均 403）
        String sys = PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4);
        long sysId = Long.valueOf(authService.register(sys, PASSWORD, "S16 系统管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'SYSTEM_ADMIN' WHERE id = ?", sysId);
        Login sysLogin = login(sys, PASSWORD);
        assertEquals(403, mvc.perform(get("/api/v1/device-categories")
                .cookie(new Cookie(AuthCookies.SESSION, sysLogin.token))).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(post("/api/v1/device-categories")
                        .header("Origin", ORIGIN).header("X-CSRF-Token", sysLogin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, sysLogin.token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + CODE + "SYS1\",\"name\":\"系统管理员无权建类别\"}"))
                .andReturn().getResponse().getStatus());

        // 资产管理员：能建
        String asset = PREFIX + "asset" + UUID.randomUUID().toString().substring(0, 4);
        long assetId = Long.valueOf(authService.register(asset, PASSWORD, "S16 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, assetId);
        Login assetLogin = login(asset, PASSWORD);
        MvcResult created = mvc.perform(post("/api/v1/device-categories")
                        .header("Origin", ORIGIN).header("X-CSRF-Token", assetLogin.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, assetLogin.token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + CODE + "ASSET1\",\"name\":\"资产管理员建的类别\"}"))
                .andReturn();
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        assertEquals("ENABLED", json.readTree(created.getResponse().getContentAsString())
                .path("data").path("status").asText());
    }

    // ---- helpers ----

    private record Login(int status, String token, String csrf) {
    }

    private Login login(String username, String password) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
        boolean ok = r.getResponse().getStatus() == 200;
        Cookie cookie = r.getResponse().getCookie(AuthCookies.SESSION);
        String csrf = ok ? json.readTree(r.getResponse().getContentAsString()).path("data").path("csrfToken").asText() : null;
        return new Login(r.getResponse().getStatus(), cookie == null ? null : cookie.getValue(), csrf);
    }

    private long createCategory(String code, String name) throws Exception {
        MvcResult res = postJson("/api/v1/device-categories", "{\"code\":\"" + code + "\",\"name\":\"" + name + "\"}");
        assertEquals(200, res.getResponse().getStatus(), res.getResponse().getContentAsString());
        return json.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createModel(String code, long categoryId, String name) throws Exception {
        MvcResult res = postJson("/api/v1/device-models",
                "{\"code\":\"" + code + "\",\"deviceCategoryId\":\"" + categoryId + "\",\"name\":\"" + name + "\"}");
        assertEquals(200, res.getResponse().getStatus(), res.getResponse().getContentAsString());
        return json.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private java.util.List<String> optionNames(String path) throws Exception {
        MvcResult res = getJson(path + "?size=100");
        java.util.List<String> names = new java.util.ArrayList<>();
        json.readTree(res.getResponse().getContentAsString()).path("data").path("items")
                .forEach(item -> names.add(item.path("name").asText()));
        return names;
    }

    private java.util.List<String> optionIds(String path) throws Exception {
        MvcResult res = getJson(path + "?size=100");
        java.util.List<String> ids = new java.util.ArrayList<>();
        json.readTree(res.getResponse().getContentAsString()).path("data").path("items")
                .forEach(item -> ids.add(item.path("id").asText()));
        return ids;
    }

    private JsonNode optionById(String path, long id) throws Exception {
        MvcResult res = getJson(path + "?size=100");
        for (JsonNode item : json.readTree(res.getResponse().getContentAsString()).path("data").path("items")) {
            if (item.path("id").asText().equals(String.valueOf(id))) {
                return item;
            }
        }
        return null;
    }

    private java.util.List<String> listCodes(String path, String q) throws Exception {
        MvcResult res = getJson(path + "?q=" + q + "&size=100");
        java.util.List<String> codes = new java.util.ArrayList<>();
        json.readTree(res.getResponse().getContentAsString()).path("data").path("items")
                .forEach(item -> codes.add(item.path("code").asText()));
        return codes;
    }

    private MvcResult postJson(String path, String body) throws Exception {
        return mvc.perform(post(path)
                        .header("Origin", ORIGIN)
                        .header("X-CSRF-Token", adminCsrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult putJson(String path, String body) throws Exception {
        return mvc.perform(put(path)
                        .header("Origin", ORIGIN)
                        .header("X-CSRF-Token", adminCsrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, adminToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult deleteJson(String path) throws Exception {
        return mvc.perform(delete(path)
                        .header("Origin", ORIGIN)
                        .header("X-CSRF-Token", adminCsrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, adminToken)))
                .andReturn();
    }

    private MvcResult getJson(String path) throws Exception {
        return mvc.perform(get(path).cookie(new Cookie(AuthCookies.SESSION, adminToken))).andReturn();
    }

    private String code(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path("code").asText();
    }

    private String code(org.springframework.test.web.servlet.RequestBuilder builder) throws Exception {
        MvcResult result = mvc.perform(builder).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("code").asText();
    }



}
