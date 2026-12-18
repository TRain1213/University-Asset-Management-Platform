package com.labasset.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.bootstrap.PasswordHasher;
import com.labasset.common.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * S11 本机真库核对：默认拒绝、角色判定、对象与实验室范围。
 *
 * 说明：业务接口（设备、耗材等）要到 S18 之后才存在，所以这里用「已有规则 + 已存在路径」验拦截器，
 * 角色通过的路径会落到 404（找不到控制器），这不是失败——它恰好证明鉴权层已放行。
 * 显式执行：mvn -B test -Dtest=AuthzTest（需 SPRING_PROFILES_ACTIVE=local）
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuthzTest {

    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S11-check-Passw0rd";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private SysUserMapper userMapper;
    @Autowired
    private SysLabMapper labMapper;

    private Long labA;
    private Long labB;
    private Long userA;
    private Long adminA;
    private Long sysadmin;

    @BeforeEach
    void seed() {
        labA = insertLab("S11-LAB-A");
        labB = insertLab("S11-LAB-B");
        userA = insertUser("s11.user", "S11 使用人员", Role.USER, labA);
        adminA = insertUser("s11.admin", "S11 资产管理员", Role.ASSET_ADMIN, labA);
        sysadmin = insertUser("s11.system", "S11 系统管理员", Role.SYSTEM_ADMIN, null);
    }

    @Test
    void roleMismatchIsForbidden() throws Exception {
        // 三角色权限严格隔离：/users 仅 SYSTEM_ADMIN 可访问；/devices 仅 USER 与 ASSET_ADMIN 可访问
        assertEquals(403, statusOf(get("/api/v1/users"), "s11.user"));
        assertEquals(403, statusOf(get("/api/v1/users"), "s11.admin"));
        assertEquals(200, statusOf(get("/api/v1/users"), "s11.system"));
        assertEquals(403, statusOf(get("/api/v1/devices"), "s11.system"));
        assertEquals(200, statusOf(get("/api/v1/devices"), "s11.admin"));
    }

    @Test
    void sharedEndpointAllowsBothAdminRoles() throws Exception {
        // S14 起 /users/options 已实现：两个管理员角色都过鉴权层，使用人员被角色规则拦住
        assertEquals(200, statusOf(get("/api/v1/users/options"), "s11.admin"));
        assertEquals(200, statusOf(get("/api/v1/users/options"), "s11.system"));
        assertEquals(403, statusOf(get("/api/v1/users/options"), "s11.user"));
    }

    @Test
    void unmatchedPathIsDeniedByDefault() throws Exception {
        assertEquals(403, statusOf(get("/api/v1/not-in-rules"), "s11.system"));
        assertEquals(403, statusOf(get("/api/v1/not-in-rules"), "s11.user"));
    }

    @Test
    void publicEndpointNeedsNoSession() throws Exception {
        mockMvc.perform(get("/api/v1/health")).andExpect(status().isOk());
    }

    @Test
    void authenticatedEndpointRejectsAnonymous() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void objectAndLabScope() {
        AccessScope userScope = AccessScope.of(userMapper.selectById(userA));
        AccessScope adminScope = AccessScope.of(userMapper.selectById(adminA));
        AccessScope systemScope = AccessScope.of(userMapper.selectById(sysadmin));

        // 使用人员：本人记录可见，他人记录按「不存在」处理
        assertTrue(userScope.canSeeOwnRecord(userA));
        assertFalse(userScope.canSeeOwnRecord(adminA));
        BusinessException ex = assertThrows(BusinessException.class, () -> userScope.requireOwnRecord(adminA));
        assertEquals("NOT_FOUND", ex.code().name());

        // 管理员统一权限：全实验室可见、列表不加实验室条件
        assertTrue(adminScope.canSeeLab(labA));
        assertTrue(adminScope.canSeeLab(labB));
        assertNull(adminScope.labFilter());

        // 系统管理员：全部可见、列表不加实验室条件
        assertTrue(systemScope.canSeeLab(labB));
        assertTrue(systemScope.canSeeOwnRecord(adminA));
        assertNull(systemScope.labFilter());
    }

    private int statusOf(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder, String username) throws Exception {
        Session session = login(username);
        MvcResult result = mockMvc.perform(builder.cookie(new Cookie(AuthCookies.SESSION, session.token()))).andReturn();
        return result.getResponse().getStatus();
    }

    private Session login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn();
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertNotNull(setCookie);
        String token = setCookie.substring((AuthCookies.SESSION + "=").length(), setCookie.indexOf(';'));
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        return new Session(token, body.path("data").path("csrfToken").asText());
    }

    private Long insertLab(String code) {
        SysLab lab = new SysLab();
        lab.setLabCode(code);
        lab.setName(code + " 实验室");
        lab.setLocation("S11 楼");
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

    private record Session(String token, String csrf) {
    }
}
