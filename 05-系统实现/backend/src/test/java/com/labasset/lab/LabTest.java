package com.labasset.lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S15 实验室维护与启停核对（不叫 *Test，默认不跑）。
 *
 * <p>重点验两件容易被糊弄过去的事：
 * <ul>
 *   <li>删除有引用的实验室必须被拒（外键 RESTRICT → 409 REFERENCE_EXISTS），不是悄悄删掉；</li>
 *   <li>停用与新业务抢同一条 sys_lab 行锁：业务在跑时停用要等；停用先提交时业务要被拒。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class LabTest {

    private static final String PREFIX = "s15check.";
    private static final String LAB_PREFIX = "S15C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S15Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired LabService labService;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;

    private String adminToken;
    private String adminCsrf;
    private long adminId;

    @BeforeEach
    void setUp() throws Exception {
        String admin = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(admin, PASSWORD, "S15 管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'SYSTEM_ADMIN', lab_id = NULL WHERE id = ?", adminId);
        Login login = login(admin, PASSWORD);
        assertEquals(200, login.status, "管理员应能登录");
        adminToken = login.token;
        adminCsrf = login.csrf;
    }

    @AfterEach
    void cleanup() {
        // 顺序有讲究：fk_user_lab 是 RESTRICT，先删人再删实验室，反了会删不掉
        jdbc.update("UPDATE sys_lab SET responsible_user_id = NULL WHERE responsible_user_id IN "
                + "(SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", LAB_PREFIX + "%");
    }

    @Test
    void createUpdateAndDuplicateCode() throws Exception {
        String code = LAB_PREFIX + "A1";
        MvcResult created = postJson("/api/v1/labs", "{\"code\":\"" + code + "\",\"name\":\"S15 实验室甲\",\"location\":\"一号楼 101\"}");
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        JsonNode data = json.readTree(created.getResponse().getContentAsString()).path("data");
        long id = data.path("id").asLong();
        assertEquals(code, data.path("code").asText());
        assertEquals("ENABLED", data.path("status").asText());
        assertTrue(data.path("createdAt").asText().endsWith("Z"), "时间必须是 UTC Z 后缀：" + data.path("createdAt").asText());

        // 编码重复
        MvcResult dup = postJson("/api/v1/labs", "{\"code\":\"" + code + "\",\"name\":\"重名实验室\"}");
        assertEquals(409, dup.getResponse().getStatus());
        assertEquals("DUPLICATE_IDENTIFIER", code(dup));

        // 编码格式非法：bean validation 统一折成 422 VALIDATION_FAILED（契约里 LabCreate 的 422）
        MvcResult badCode = postJson("/api/v1/labs", "{\"code\":\"S15 C!\",\"name\":\"非法编码\"}");
        assertEquals(422, badCode.getResponse().getStatus());
        assertEquals("VALIDATION_FAILED", code(badCode));

        // 改资料：编码不在请求体里，改不了
        MvcResult updated = putJson("/api/v1/labs/" + id, "{\"name\":\"S15 实验室甲（改名）\",\"location\":\"二号楼 202\"}");
        assertEquals(200, updated.getResponse().getStatus());
        JsonNode after = json.readTree(updated.getResponse().getContentAsString()).path("data");
        assertEquals("S15 实验室甲（改名）", after.path("name").asText());
        assertEquals("二号楼 202", after.path("location").asText());
        assertEquals(code, after.path("code").asText(), "编码必须保持不变");

        // 省略可空字段 = 清空
        MvcResult cleared = putJson("/api/v1/labs/" + id, "{\"name\":\"S15 实验室甲（改名）\"}");
        assertTrue(json.readTree(cleared.getResponse().getContentAsString()).path("data").path("location").isNull());

        // 不存在的实验室
        assertEquals(404, getJson("/api/v1/labs/99999999").getResponse().getStatus());
    }

    @Test
    void deleteBlockedWhenReferenced() throws Exception {
        long emptyLab = createLab(LAB_PREFIX + "DEL1");
        MvcResult removed = deleteJson("/api/v1/labs/" + emptyLab);
        assertEquals(200, removed.getResponse().getStatus());
        assertEquals(404, getJson("/api/v1/labs/" + emptyLab).getResponse().getStatus());

        long usedLab = createLab(LAB_PREFIX + "DEL2");
        String username = PREFIX + "user" + UUID.randomUUID().toString().substring(0, 4);
        long userId = Long.valueOf(authService.register(username, PASSWORD, "S15 使用人员", null).id());
        jdbc.update("UPDATE sys_user SET lab_id = ? WHERE id = ?", usedLab, userId);

        MvcResult blocked = deleteJson("/api/v1/labs/" + usedLab);
        assertEquals(409, blocked.getResponse().getStatus(), blocked.getResponse().getContentAsString());
        assertEquals("REFERENCE_EXISTS", code(blocked));
        assertEquals(200, getJson("/api/v1/labs/" + usedLab).getResponse().getStatus());
    }

    @Test
    void statusToggleChangesOptionsAndIsIdempotent() throws Exception {
        String code = LAB_PREFIX + "OPT1";
        long id = createLab(code);

        assertTrue(optionCodes().contains(code), "启用中的实验室应出现在选项里");

        MvcResult disabled = putJson("/api/v1/labs/" + id + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals(200, disabled.getResponse().getStatus());
        assertEquals("DISABLED", json.readTree(disabled.getResponse().getContentAsString()).path("data").path("status").asText());
        assertTrue(!optionCodes().contains(code), "停用后不应再出现在选项里");

        // 再停一次：按成功返回，不报错
        MvcResult again = putJson("/api/v1/labs/" + id + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals(200, again.getResponse().getStatus());

        // 列表按状态过滤能看到它
        MvcResult list = getJson("/api/v1/labs?q=" + code + "&status=DISABLED");
        assertEquals(1, json.readTree(list.getResponse().getContentAsString()).path("data").path("total").asInt());

        MvcResult enabled = putJson("/api/v1/labs/" + id + "/status", "{\"status\":\"ENABLED\"}");
        assertEquals("ENABLED", json.readTree(enabled.getResponse().getContentAsString()).path("data").path("status").asText());
        assertTrue(optionCodes().contains(code));
    }

    @Test
    void assetAdminOnlySeesOwnLab() throws Exception {
        String codeA = LAB_PREFIX + "OWN1";
        long labA = createLab(codeA);
        long labB = createLab(LAB_PREFIX + "OWN2");

        String username = PREFIX + "asset" + UUID.randomUUID().toString().substring(0, 4);
        long assetId = Long.valueOf(authService.register(username, PASSWORD, "S15 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labA, assetId);

        Login asset = login(username, PASSWORD);
        assertEquals(200, asset.status);

        MvcResult list = mvc.perform(get("/api/v1/labs?size=100").cookie(new Cookie(AuthCookies.SESSION, asset.token))).andReturn();
        assertEquals(403, list.getResponse().getStatus(), "资产管理员不能访问实验室管理列表");

        MvcResult other = mvc.perform(get("/api/v1/labs/" + labB).cookie(new Cookie(AuthCookies.SESSION, asset.token))).andReturn();
        assertEquals(403, other.getResponse().getStatus(), "资产管理员不能访问实验室管理详情");

        MvcResult assetOptions = mvc.perform(get("/api/v1/labs/options").cookie(new Cookie(AuthCookies.SESSION, asset.token))).andReturn();
        assertEquals(200, assetOptions.getResponse().getStatus(), "资产管理员可使用实验室下拉选项");

        // 使用人员不能看维护列表（角色级 403）——S14-U4 一并验
        String user = PREFIX + "plain" + UUID.randomUUID().toString().substring(0, 4);
        authService.register(user, PASSWORD, "S15 普通用户", null);
        Login plain = login(user, PASSWORD);
        MvcResult forbidden = mvc.perform(get("/api/v1/labs").cookie(new Cookie(AuthCookies.SESSION, plain.token))).andReturn();
        assertEquals(403, forbidden.getResponse().getStatus());
        assertEquals("FORBIDDEN", code(forbidden));

        // 但选项对三类角色都开放
        MvcResult options = mvc.perform(get("/api/v1/labs/options").cookie(new Cookie(AuthCookies.SESSION, plain.token))).andReturn();
        assertEquals(200, options.getResponse().getStatus());
    }

    @Test
    void disableWaitsForInFlightBusinessThenBlocksNewOnes() throws Exception {
        long labId = createLab(LAB_PREFIX + "LOCK1");
        TransactionTemplate tx = new TransactionTemplate(txManager);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicLong businessCommittedAt = new AtomicLong();
        AtomicLong disableReturnedAt = new AtomicLong();
        try {
            Future<?> business = pool.submit(() -> tx.execute(status -> {
                labService.lockEnabledForNewBusiness(labId);
                sleep(700);
                businessCommittedAt.set(System.currentTimeMillis());
                return null;
            }));

            Thread.sleep(150);
            Future<?> disabling = pool.submit(() -> tx.execute(status -> {
                labService.setStatus(labId, "DISABLED");
                disableReturnedAt.set(System.currentTimeMillis());
                return null;
            }));

            business.get(15, TimeUnit.SECONDS);
            disabling.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertTrue(disableReturnedAt.get() >= businessCommittedAt.get(),
                "停用必须等业务事务提交后才返回：disable=" + disableReturnedAt.get() + " business=" + businessCommittedAt.get());
        assertEquals(0, jdbc.queryForObject("SELECT enabled FROM sys_lab WHERE id = ?", Integer.class, labId));

        // 停用生效后，新业务进不来
        BusinessException blocked = assertThrows(BusinessException.class, () -> labService.lockEnabledForNewBusiness(labId));
        assertEquals(ErrorCode.STATE_CONFLICT, blocked.code());
    }

    @Test
    void businessWaitsForDisableThenIsRejected() throws Exception {
        long labId = createLab(LAB_PREFIX + "LOCK2");
        TransactionTemplate tx = new TransactionTemplate(txManager);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> disabling = pool.submit(() -> tx.execute(status -> {
                labService.setStatus(labId, "DISABLED");
                sleep(400);
                return null;
            }));
            Thread.sleep(120);
            Future<Boolean> business = pool.submit(() -> {
                try {
                    tx.execute(status -> {
                        labService.lockEnabledForNewBusiness(labId);
                        return null;
                    });
                    return Boolean.FALSE;
                } catch (BusinessException rejected) {
                    return rejected.code() == ErrorCode.STATE_CONFLICT;
                }
            });
            disabling.get(15, TimeUnit.SECONDS);
            assertTrue(business.get(15, TimeUnit.SECONDS), "停用先提交时，后到的业务必须被拒");
        } finally {
            pool.shutdownNow();
        }
    }

    // ---- helpers ----

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private List<String> optionCodes() throws Exception {
        MvcResult res = getJson("/api/v1/labs/options?size=100");
        assertEquals(200, res.getResponse().getStatus(), res.getResponse().getContentAsString());
        JsonNode items = json.readTree(res.getResponse().getContentAsString()).path("data").path("items");
        List<String> codes = new ArrayList<>();
        items.forEach(item -> codes.add(item.path("code").asText()));
        return codes;
    }

    private long createLab(String code) throws Exception {
        MvcResult res = postJson("/api/v1/labs", "{\"code\":\"" + code + "\",\"name\":\"" + code + " 实验室\"}");
        assertEquals(200, res.getResponse().getStatus(), res.getResponse().getContentAsString());
        return json.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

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
}
