package com.labasset.idempotency;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S13 幂等核对（不叫 *Test，默认不跑）。
 *
 * 用测试专用的 /api/v1/test/echo（只在测试上下文注册），规则文件也换成测试版，
 * 断言集中在「执行次数」与「T02 行状态」，不依赖业务接口。
 */
@SpringBootTest(properties = {
        "labasset.security.roles-file=classpath:security/api-roles-test.json",
        "labasset.idempotency.rules-file=classpath:security/api-idempotency-test.json"
})
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Import(IdempotencyTestController.class)
class IdempotencyTest {

    private static final String PREFIX = "s13check.";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S13Passw0rd!1";
    private static final String ECHO = "/api/v1/test/echo";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired SysUserMapper userMapper;
    @Autowired JdbcTemplate jdbc;

    private Long userId;
    private String sessionToken;

    @BeforeEach
    void setUp() throws Exception {
        IdempotencyTestController.EXECUTIONS.set(0);
        String username = PREFIX + UUID.randomUUID().toString().substring(0, 8);
        userId = Long.valueOf(authService.register(username, PASSWORD, "S13 用例", null).id());
        MvcResult login = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andReturn();
        sessionToken = login.getResponse().getCookie(AuthCookies.SESSION).getValue();
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
    }

    @Test
    void requiresKeyWhenListed() throws Exception {
        MvcResult result = call("{\"a\":1}", null);
        assertEquals(400, result.getResponse().getStatus());
        assertEquals("BAD_REQUEST", code(result));
        assertEquals(0, IdempotencyTestController.EXECUTIONS.get());
    }

    @Test
    void malformedKeyRejected() throws Exception {
        MvcResult result = call("{\"a\":1}", "short");
        assertEquals(400, result.getResponse().getStatus());
        assertEquals("BAD_REQUEST", code(result));
    }

    @Test
    void sameKeySameBodyReplays() throws Exception {
        String key = UUID.randomUUID().toString();
        MvcResult first = call("{\"amount\":5}", key);
        assertEquals(200, first.getResponse().getStatus());
        JsonNode firstBody = json.readTree(first.getResponse().getContentAsString());

        MvcResult second = call("{\"amount\":5}", key);
        assertEquals(200, second.getResponse().getStatus());
        assertEquals("true", second.getResponse().getHeader("Idempotent-Replayed"));
        JsonNode secondBody = json.readTree(second.getResponse().getContentAsString());

        assertEquals(1, IdempotencyTestController.EXECUTIONS.get(), "同键同载荷只能执行一次");
        assertEquals(firstBody, secondBody, "回放的响应体必须与首次完全一致");
    }

    @Test
    void sameKeyDifferentBodyConflicts() throws Exception {
        String key = UUID.randomUUID().toString();
        assertEquals(200, call("{\"amount\":5}", key).getResponse().getStatus());
        MvcResult conflict = call("{\"amount\":6}", key);
        assertEquals(409, conflict.getResponse().getStatus());
        assertEquals("IDEMPOTENCY_CONFLICT", code(conflict));
        assertEquals(1, IdempotencyTestController.EXECUTIONS.get());
    }

    @Test
    void differentKeysExecuteTwice() throws Exception {
        assertEquals(200, call("{\"amount\":5}", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(200, call("{\"amount\":5}", UUID.randomUUID().toString()).getResponse().getStatus());
        assertEquals(2, IdempotencyTestController.EXECUTIONS.get());
    }

    @Test
    void failureReleasesKeyForRetry() throws Exception {
        String key = UUID.randomUUID().toString();
        MvcResult failed = call("{\"boom\":true}", key);
        assertEquals(409, failed.getResponse().getStatus());
        assertEquals(0, IdempotencyTestController.EXECUTIONS.get());

        MvcResult retry = call("{\"boom\":true}", key);
        assertEquals(409, retry.getResponse().getStatus(), "失败后占位应已释放，因此是重新执行而不是回放");

        MvcResult ok = call("{\"amount\":7}", key);
        assertNotEquals(409, ok.getResponse().getStatus());
        assertEquals(1, IdempotencyTestController.EXECUTIONS.get());
    }

    @Test
    void expiredRecordIsReclaimed() throws Exception {
        String key = UUID.randomUUID().toString();
        assertEquals(200, call("{\"amount\":1}", key).getResponse().getStatus());
        assertEquals(1, IdempotencyTestController.EXECUTIONS.get());

        jdbc.update("UPDATE sys_request_token SET created_at = UTC_TIMESTAMP(6) - INTERVAL 2 DAY, "
                + "expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 DAY WHERE user_id = ?", userId);

        MvcResult again = call("{\"amount\":1}", key);
        assertEquals(200, again.getResponse().getStatus());
        assertEquals(2, IdempotencyTestController.EXECUTIONS.get(), "过期记录按新请求重新执行，不自动重放旧结果");
    }

    @Test
    void concurrentSameKeyExecutesOnce() throws Exception {
        String key = UUID.randomUUID().toString();
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        List<Integer> other = new ArrayList<>();
        List<String> detail = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                try {
                    start.await();
                    MvcResult r = call("{\"amount\":9}", key);
                    int status = r.getResponse().getStatus();
                    if (status == 200) {
                        ok.incrementAndGet();
                    } else if (status == 409) {
                        conflict.incrementAndGet();
                    } else {
                        synchronized (other) {
                            other.add(status);
                            detail.add(r.getResponse().getContentAsString());
                        }
                    }
                } catch (Exception e) {
                    synchronized (other) {
                        other.add(-1);
                    }
                } finally {
                    done.countDown();
                }
            });
            t.start();
        }
        start.countDown();
        done.await();

        assertEquals(1, IdempotencyTestController.EXECUTIONS.get(), "并发同键只能有一次真实执行");
        assertEquals(threads, ok.get() + conflict.get() + other.size());
        assertEquals(0, other.size(), "不该出现 200/409 之外的状态： " + other + " 详情=" + detail);
    }

    @Test
    void sameKeyDifferentPathIdConflicts() throws Exception {
        String key = UUID.randomUUID().toString();
        MvcResult first = callPath(ECHO + "/101", "{\"amount\":1}", key);
        assertEquals(200, first.getResponse().getStatus());
        assertEquals(1, IdempotencyTestController.EXECUTIONS.get());

        MvcResult second = callPath(ECHO + "/202", "{\"amount\":1}", key);
        assertEquals(409, second.getResponse().getStatus(), "同键跨资源 ID 必须按指纹冲突拒绝");
        assertEquals("IDEMPOTENCY_CONFLICT", code(second));
        assertEquals(1, IdempotencyTestController.EXECUTIONS.get(), "冲突请求不该再次进入控制器");
    }

    @Test
    void authLoginDoesNotNeedKey() throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody-s13\",\"password\":\"whatever-1234\"}"))
                .andReturn();
        assertEquals(401, result.getResponse().getStatus(), "认证接口是幂等例外，缺 key 不该是 400");
    }

    private MvcResult call(String body, String key) throws Exception {
        return callPath(ECHO, body, key);
    }

    private MvcResult callPath(String path, String body, String key) throws Exception {
        var request = post(path)
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", csrf())
                .cookie(new Cookie(AuthCookies.SESSION, sessionToken))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (key != null) {
            request = request.header("Idempotency-Key", key);
        }
        return mvc.perform(request).andReturn();
    }

    private String csrfCache;

    private String csrf() throws Exception {
        if (csrfCache != null) {
            return csrfCache;
        }
        MvcResult me = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/v1/auth/me").cookie(new Cookie(AuthCookies.SESSION, sessionToken)))
                .andReturn();
        csrfCache = json.readTree(me.getResponse().getContentAsString()).path("data").path("csrfToken").asText();
        return csrfCache;
    }

    private String code(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path("code").asText();
    }
}
