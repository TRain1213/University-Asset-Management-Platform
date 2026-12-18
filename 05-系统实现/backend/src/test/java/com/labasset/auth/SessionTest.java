package com.labasset.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysSessionMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.common.BusinessException;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * S12 会话失效与停用即时生效的本机核对（不叫 *Test，默认不跑）。
 *
 * 覆盖：认证版本变更、账号停用、改口令后旧会话与旧凭据、并发下旧凭据拿到的会话也必须失效、
 * 改口令必须带 CSRF。全部用 `s12check.` 前缀的临时账号，结束后按前缀删除。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class SessionTest {

    private static final String PREFIX = "s12check.";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String OLD_PASSWORD = "OldPassw0rd!1";
    private static final String NEW_PASSWORD = "NewPassw0rd!2";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired SessionService sessionService;
    @Autowired SysUserMapper userMapper;
    @Autowired SysSessionMapper sessionMapper;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
    }

    @Test
    void versionBumpInvalidatesSession() throws Exception {
        String username = PREFIX + "bump";
        Long id = register(username);
        Login login = login(username, OLD_PASSWORD);
        assertEquals(200, login.status);

        userMapper.bumpAuthVersion(id);

        assertEquals(401, meStatus(login.sessionToken));
        BusinessException ex = assertThrows(BusinessException.class, () -> sessionService.require(login.sessionToken));
        assertEquals("UNAUTHENTICATED", ex.code().name());
    }

    @Test
    void disabledUserSessionRejected() throws Exception {
        String username = PREFIX + "disabled";
        Long id = register(username);
        Login login = login(username, OLD_PASSWORD);
        assertEquals(200, login.status);

        jdbc.update("UPDATE sys_user SET enabled = 0 WHERE id = ?", id);

        assertEquals(401, meStatus(login.sessionToken));
        assertEquals(401, login(username, OLD_PASSWORD).status);
    }

    @Test
    void passwordChangeKillsOldSessionAndOldCredential() throws Exception {
        String username = PREFIX + "change";
        Long id = register(username);
        Login login = login(username, OLD_PASSWORD);
        assertEquals(200, login.status);

        MvcResult changed = mvc.perform(post("/api/v1/auth/password-change")
                        .header("Origin", ORIGIN)
                        .header("X-CSRF-Token", login.csrf)
                        .cookie(new Cookie(AuthCookies.SESSION, login.sessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + OLD_PASSWORD + "\",\"newPassword\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = json.readTree(changed.getResponse().getContentAsString());
        assertEquals(1, body.path("data").path("revokedSessions").asInt());

        // 旧会话：下一个请求即失效（读写都一样，这里验读）
        assertEquals(401, meStatus(login.sessionToken));
        // 旧凭据：不能再登录
        Login oldAgain = login(username, OLD_PASSWORD);
        assertEquals(401, oldAgain.status);
        assertEquals("INVALID_CREDENTIALS", oldAgain.errorCode);
        // 新凭据：可以登录
        assertEquals(200, login(username, NEW_PASSWORD).status);
        // 版本已递增
        SysUser after = userMapper.selectById(id);
        assertEquals(2L, after.getAuthVersion());
    }

    @Test
    void passwordChangeRequiresCsrf() throws Exception {
        String username = PREFIX + "csrf";
        register(username);
        Login login = login(username, OLD_PASSWORD);
        assertEquals(200, login.status);

        mvc.perform(post("/api/v1/auth/password-change")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, login.sessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + OLD_PASSWORD + "\",\"newPassword\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
        // 被拒时口令未变
        assertEquals(200, login(username, OLD_PASSWORD).status);
    }

    @Test
    void wrongCurrentPasswordIsRejected() throws Exception {
        String username = PREFIX + "wrongcur";
        register(username);
        Login login = login(username, OLD_PASSWORD);

        mvc.perform(post("/api/v1/auth/password-change")
                        .header("Origin", ORIGIN)
                        .header("X-CSRF-Token", login.csrf)
                        .cookie(new Cookie(AuthCookies.SESSION, login.sessionToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"NotMyPassword1\",\"newPassword\":\"" + NEW_PASSWORD + "\"}"))
                .andExpect(status().isConflict());
        // 失败不留痕：旧会话仍可用、旧口令仍是有效口令
        assertEquals(200, meStatus(login.sessionToken));
        assertEquals(200, login(username, OLD_PASSWORD).status);
    }

    /**
     * 并发：一边用旧口令登录、一边改口令。改口令提交后，任何凭旧口令签发的会话都必须失效
     * （它们要么在提交前签发——版本已变；要么在提交后根本登录不上）。
     */
    @Test
    void oldCredentialRaceLeavesNoUsableSession() throws Exception {
        String username = PREFIX + "race";
        register(username);
        Login keeper = login(username, OLD_PASSWORD);
        assertEquals(200, keeper.status);

        int threads = 6;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        AtomicInteger succeeded = new AtomicInteger();
        List<String> tokens = new ArrayList<>();
        List<Throwable> errors = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                try {
                    start.await();
                    Login attempt = login(username, OLD_PASSWORD);
                    if (attempt.status == 200) {
                        succeeded.incrementAndGet();
                        synchronized (tokens) {
                            tokens.add(attempt.sessionToken);
                        }
                    } else if (attempt.status != 401) {
                        synchronized (errors) {
                            errors.add(new AssertionError("unexpected login status: " + attempt.status));
                        }
                    }
                } catch (Throwable e) {
                    synchronized (errors) {
                        errors.add(e);
                    }
                } finally {
                    done.countDown();
                }
            });
            t.start();
        }
        start.countDown();
        Thread.sleep(30);
        authService.changePassword(sessionService.require(keeper.sessionToken), OLD_PASSWORD, NEW_PASSWORD);
        done.await();

        assertTrue(errors.isEmpty(), "并发登录线程不应抛出异常或非 200/401 状态: " + errors);
        for (String token : tokens) {
            assertEquals(401, meStatus(token), "旧口令签发的会话在改口令后必须失效");
            assertThrows(BusinessException.class, () -> sessionService.require(token));
        }
        assertEquals(401, login(username, OLD_PASSWORD).status);
        assertEquals(200, login(username, NEW_PASSWORD).status);
    }

    // ---- helpers ----

    private Long register(String username) {
        RegisteredView view = authService.register(username, OLD_PASSWORD, "S12 用例", null);
        assertNotNull(view.id());
        return Long.valueOf(view.id());
    }

    private record Login(int status, String sessionToken, String csrf, String errorCode) {
    }

    private Login login(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
        int status = result.getResponse().getStatus();
        JsonNode body = json.readTree(result.getResponse().getContentAsString());
        String token = null;
        Cookie cookie = result.getResponse().getCookie(AuthCookies.SESSION);
        if (cookie != null) {
            token = cookie.getValue();
        }
        String csrf = body.path("data").path("csrfToken").asText(null);
        String code = body.path("code").asText("");
        return new Login(status, token, csrf, "OK".equals(code) ? "" : code);
    }

    private int meStatus(String token) throws Exception {
        return mvc.perform(get("/api/v1/auth/me").cookie(new Cookie(AuthCookies.SESSION, token)))
                .andReturn().getResponse().getStatus();
    }
}
