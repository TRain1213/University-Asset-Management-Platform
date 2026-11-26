package com.labasset.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.bootstrap.PasswordHasher;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * S09 本机真库核对：三类账号登录、退出后旧会话失效、错误密码与不存在账号提示一致。
 *
 * 类名故意不以 Test 结尾，避免默认 mvn test 在无数据库环境上失败；
 * 需要显式执行：mvn -B test -Dtest=S09AuthLocalCheck
 * 全程 @Transactional，结束回滚，不留下任何账号或会话。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class S09AuthLocalCheck {

    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S09-check-Passw0rd";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private SysUserMapper userMapper;
    @Autowired
    private SysLabMapper labMapper;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void threeRolesCanLoginAndLogoutInvalidatesSession() throws Exception {
        Long labId = insertLab("S09-LAB-01");
        insertUser("s09.user", "用户甲", Role.USER, labId);
        insertUser("s09.admin", "资产管理员", Role.ASSET_ADMIN, labId);
        insertUser("s09.system", "系统管理员", Role.SYSTEM_ADMIN, null);
        List<String> roles = List.of("s09.user", "s09.admin", "s09.system");

        for (String username : roles) {
            JsonNode login = loginOk(username, PASSWORD);
            String role = login.path("data").path("role").asText();
            assertEquals(expectedRole(username), role, "登录返回角色应与账号角色一致");
            assertEquals(username, login.path("data").path("username").asText());
            assertTrue(login.path("data").path("csrfToken").asText().length() > 20);
            assertTrue(login.path("data").path("sessionExpiresAt").asText().endsWith("Z"));
            String token = login.path("token").asText();
            String csrf = login.path("data").path("csrfToken").asText();

            // GET me：同一会话能取回自己，且不轮换 token
            MvcResult me = mockMvc.perform(get("/api/v1/auth/me").cookie(new Cookie(AuthCookies.SESSION, token)))
                    .andExpect(status().isOk()).andReturn();
            JsonNode meBody = objectMapper.readTree(me.getResponse().getContentAsString(StandardCharsets.UTF_8));
            assertEquals(username, meBody.path("data").path("username").asText());
            assertEquals(csrf, meBody.path("data").path("csrfToken").asText(), "GET me 应能由 Cookie 重算出同一 CSRF 令牌");
            assertTrue(me.getResponse().getHeader("Cache-Control").contains("no-store"));

            // 退出：缺 CSRF 先 403，带 CSRF 才成功
            mockMvc.perform(post("/api/v1/auth/logout")
                            .header("Origin", ORIGIN)
                            .cookie(new Cookie(AuthCookies.SESSION, token)))
                    .andExpect(status().isForbidden());
            MvcResult logout = mockMvc.perform(post("/api/v1/auth/logout")
                            .header("Origin", ORIGIN)
                            .header(AuthCookies.CSRF_HEADER, csrf)
                            .cookie(new Cookie(AuthCookies.SESSION, token)))
                    .andExpect(status().isOk()).andReturn();
            JsonNode logoutBody = objectMapper.readTree(logout.getResponse().getContentAsString(StandardCharsets.UTF_8));
            assertTrue(logoutBody.path("data").path("loggedOut").asBoolean());
            assertTrue(logout.getResponse().getHeader("Set-Cookie").contains("Max-Age=0"));

            // 退出后原令牌立即失效
            mockMvc.perform(get("/api/v1/auth/me").cookie(new Cookie(AuthCookies.SESSION, token)))
                    .andExpect(status().isUnauthorized());
        }

        // 库内不存明文：哈希串是 pbkdf2 格式且不含口令本身
        for (String username : roles) {
            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT password_hash, auth_version FROM sys_user WHERE username = ?", username);
            String hash = String.valueOf(row.get("password_hash"));
            assertTrue(hash.startsWith("pbkdf2-sha256$"));
            assertTrue(!hash.contains(PASSWORD));
            assertEquals(1L, ((Number) row.get("auth_version")).longValue());
        }
        // 会话只存 32 字节摘要
        Map<String, Object> sessionRow = jdbc.queryForMap(
                "SELECT LENGTH(token_hash) AS th, LENGTH(csrf_token_hash) AS ch FROM sys_session s "
                        + "JOIN sys_user u ON u.id = s.user_id WHERE u.username = ? ORDER BY s.id DESC LIMIT 1", "s09.user");
        assertEquals(32, ((Number) sessionRow.get("th")).intValue());
        assertEquals(32, ((Number) sessionRow.get("ch")).intValue());
        Integer plainHits = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_session WHERE HEX(token_hash) LIKE ? ", Integer.class,
                "%" + hexOf(PASSWORD) + "%");
        assertEquals(0, plainHits);
    }

    @Test
    void wrongPasswordAndUnknownAccountGiveSameAnswer() throws Exception {
        insertLab("S09-LAB-02");
        insertUser("s09.exists", "存在账号", Role.USER, null);

        MvcResult wrong = mockMvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"s09.exists\",\"password\":\"definitely-wrong\"}"))
                .andExpect(status().isUnauthorized()).andReturn();
        MvcResult unknown = mockMvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"s09.nobody\",\"password\":\"definitely-wrong\"}"))
                .andExpect(status().isUnauthorized()).andReturn();

        JsonNode a = objectMapper.readTree(wrong.getResponse().getContentAsString(StandardCharsets.UTF_8));
        JsonNode b = objectMapper.readTree(unknown.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(a.path("code").asText(), b.path("code").asText());
        assertEquals("INVALID_CREDENTIALS", a.path("code").asText());
        assertEquals(a.path("data").path("message").asText(), b.path("data").path("message").asText());
        assertNull(wrong.getResponse().getHeader("Set-Cookie"));
        assertNull(unknown.getResponse().getHeader("Set-Cookie"));
    }

    @Test
    void disabledAccountIsRejectedWithSameAnswer() throws Exception {
        insertLab("S09-LAB-03");
        Long id = insertUser("s09.disabled", "停用账号", Role.USER, null);
        jdbc.update("UPDATE sys_user SET enabled = 0 WHERE id = ?", id);
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"s09.disabled\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized()).andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals("INVALID_CREDENTIALS", body.path("code").asText());
    }

    @Test
    void loginRequiresSameOriginJsonBody() throws Exception {
        insertUser("s09.origin", "来源账号", Role.USER, null);
        // 缺 Origin/Referer：按契约 403
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"s09.origin\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
        // 非白名单来源
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("Origin", "http://evil.example")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"s09.origin\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
        // 未知字段 422（S18 起统一按 bean validation 处理，报文语法错误才是 400）
        mockMvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"s09.origin\",\"password\":\"" + PASSWORD + "\",\"role\":\"SYSTEM_ADMIN\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    private JsonNode loginOk(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertNotNull(setCookie);
        assertTrue(setCookie.startsWith(AuthCookies.SESSION + "="));
        String token = setCookie.substring((AuthCookies.SESSION + "=").length(), setCookie.indexOf(';'));
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        ((com.fasterxml.jackson.databind.node.ObjectNode) body).put("token", token);
        return body;
    }

    private String expectedRole(String username) {
        return switch (username) {
            case "s09.user" -> "USER";
            case "s09.admin" -> "ASSET_ADMIN";
            default -> "SYSTEM_ADMIN";
        };
    }

    private Long insertLab(String code) {
        SysLab lab = new SysLab();
        lab.setLabCode(code);
        lab.setName(code + " 实验室");
        lab.setLocation("S09 楼 101");
        labMapper.insert(lab);
        return lab.getId();
    }

    private Long insertUser(String username, String displayName, Role role, Long labId) {
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPasswordHash(PasswordHasher.hash(PASSWORD.toCharArray()));
        user.setDisplayName(displayName);
        user.setRole(role);
        user.setLabId(labId);
        user.setEnabled(1);
        user.setAuthVersion(1L);
        userMapper.insert(user);
        return user.getId();
    }

    private String hexOf(String value) {
        StringBuilder sb = new StringBuilder();
        for (byte b : value.getBytes(StandardCharsets.UTF_8)) {
            sb.append(String.format("%02X", b));
        }
        return sb.toString();
    }
}
