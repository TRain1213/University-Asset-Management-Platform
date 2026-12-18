package com.labasset.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.account.mapper.SysUserMapper;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S14 人员管理核对（不叫 *Test，默认不跑）。
 *
 * 用真实库：管理员账号由「注册 + 改库角色」造出来（口令哈希仍是注册流程生成的可登录值），
 * 全部临时数据用 `s14check.` 前缀，结束后按前缀清干净。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class UserTest {

    private static final String PREFIX = "s14check.";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S14Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired SysUserMapper userMapper;
    @Autowired JdbcTemplate jdbc;

    private String adminToken;
    private String adminCsrf;
    private long adminId;
    private long labId;
    /** S44 缺陷单 D1：setUp 里临时停用的种子系统管理员，cleanup 必须还原。 */
    private java.util.List<Long> disabledSeedAdmins = new java.util.ArrayList<>();

    @BeforeEach
    void setUp() throws Exception {
        String admin = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.valueOf(authService.register(admin, PASSWORD, "S14 管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'SYSTEM_ADMIN', lab_id = NULL WHERE id = ?", adminId);
        // 库里可能已有其他启用中的系统管理员（如初始化种子），这里临时停用，保证「最后一名」可测；
        // 停用过的种子账号必须在 cleanup() 里还原，否则本机库 admin 会长期不可登录（S44 缺陷单 D1）
        disabledSeedAdmins = jdbc.queryForList(
                "SELECT id FROM sys_user WHERE role = 'SYSTEM_ADMIN' AND enabled = 1 AND username NOT LIKE ?",
                Long.class, PREFIX + "%");
        jdbc.update("UPDATE sys_user SET enabled = 0 WHERE role = 'SYSTEM_ADMIN' AND id <> ?", adminId);

        Login login = login(admin, PASSWORD);
        assertEquals(200, login.status, "管理员应能登录");
        adminToken = login.token;
        adminCsrf = login.csrf;

        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
    }

    @AfterEach
    void cleanup() {
        // S17 起人员的四类操作会写 biz_log，且 fk_log_actor 是 RESTRICT：不先删日志就删不掉人
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("UPDATE sys_lab SET responsible_user_id = NULL WHERE responsible_user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        // 还原 setUp 里停用掉的种子管理员，并断言还原成功（D1 的回归点）
        for (Long id : disabledSeedAdmins) {
            jdbc.update("UPDATE sys_user SET enabled = 1 WHERE id = ?", id);
            Integer enabled = jdbc.queryForObject("SELECT enabled FROM sys_user WHERE id = ?", Integer.class, id);
            org.junit.jupiter.api.Assertions.assertEquals(1, enabled, "种子系统管理员停用后未还原（D1）");
        }
        disabledSeedAdmins.clear();
    }

    @Test
    void createRulesByRole() throws Exception {
        // 资产管理员必须挂实验室
        MvcResult noLab = postJson("/api/v1/users", "{\"username\":\"" + PREFIX + "a1\",\"password\":\"" + PASSWORD
                + "\",\"name\":\"资产甲\",\"role\":\"ASSET_ADMIN\"}");
        assertEquals(422, noLab.getResponse().getStatus());
        assertEquals("VALIDATION_FAILED", code(noLab));

        // 系统管理员不能挂实验室
        MvcResult sysWithLab = postJson("/api/v1/users", "{\"username\":\"" + PREFIX + "a2\",\"password\":\"" + PASSWORD
                + "\",\"name\":\"系统甲\",\"role\":\"SYSTEM_ADMIN\",\"labId\":\"" + labId + "\"}");
        assertEquals(422, sysWithLab.getResponse().getStatus());

        // 资产管理员指向不存在的实验室
        MvcResult badLab = postJson("/api/v1/users", "{\"username\":\"" + PREFIX + "a3\",\"password\":\"" + PASSWORD
                + "\",\"name\":\"资产乙\",\"role\":\"ASSET_ADMIN\",\"labId\":\"999999\"}");
        assertEquals(409, badLab.getResponse().getStatus());
        assertEquals("INVALID_REFERENCE", code(badLab));

        // 合法：资产管理员挂启用中的实验室
        MvcResult ok = postJson("/api/v1/users", "{\"username\":\"" + PREFIX + "a4\",\"password\":\"" + PASSWORD
                + "\",\"name\":\"资产丙\",\"role\":\"ASSET_ADMIN\",\"labId\":\"" + labId + "\"}");
        assertEquals(200, ok.getResponse().getStatus());
        JsonNode data = json.readTree(ok.getResponse().getContentAsString()).path("data");
        assertEquals("ASSET_ADMIN", data.path("role").asText());
        assertEquals(String.valueOf(labId), data.path("labId").asText());
        assertEquals("ENABLED", data.path("status").asText());
        assertTrue(data.path("id").asText().matches("[0-9]+"));

        // 登录名重复
        MvcResult dup = postJson("/api/v1/users", "{\"username\":\"" + PREFIX + "a4\",\"password\":\"" + PASSWORD
                + "\",\"name\":\"重名\",\"role\":\"USER\"}");
        assertEquals(409, dup.getResponse().getStatus());
        assertEquals("DUPLICATE_IDENTIFIER", code(dup));
    }

    @Test
    void listFiltersAndPagination() throws Exception {
        for (int i = 0; i < 3; i++) {
            createUser(PREFIX + "list" + i, "USER");
        }
        MvcResult page = getJson("/api/v1/users?q=" + PREFIX + "list&size=2&page=1");
        assertEquals(200, page.getResponse().getStatus());
        JsonNode data = json.readTree(page.getResponse().getContentAsString()).path("data");
        assertEquals(3, data.path("total").asInt());
        assertEquals(2, data.path("items").size());
        assertEquals(2, data.path("totalPages").asInt());

        MvcResult page2 = getJson("/api/v1/users?q=" + PREFIX + "list&size=2&page=2");
        assertEquals(1, json.readTree(page2.getResponse().getContentAsString()).path("data").path("items").size());

        MvcResult empty = getJson("/api/v1/users?q=" + PREFIX + "list&size=2&page=9");
        assertEquals(0, json.readTree(empty.getResponse().getContentAsString()).path("data").path("items").size());
    }

    @Test
    void updateOnlyTouchesNameAndContact() throws Exception {
        long id = createUser(PREFIX + "upd", "USER");
        MvcResult updated = putJson("/api/v1/users/" + id, "{\"name\":\"改名后\",\"contact\":\"13900001111\"}");
        assertEquals(200, updated.getResponse().getStatus());
        JsonNode data = json.readTree(updated.getResponse().getContentAsString()).path("data");
        assertEquals("改名后", data.path("name").asText());
        assertEquals("13900001111", data.path("contact").asText());
        assertEquals("USER", data.path("role").asText());

        // 带 role 字段应被拒绝（additionalProperties:false）
        // 未知字段按契约归 VALIDATION_FAILED（422）；S18 起统一到这个口径，早前记的 400 作废
        MvcResult bad = putJson("/api/v1/users/" + id, "{\"name\":\"改名后\",\"role\":\"SYSTEM_ADMIN\"}");
        assertEquals(422, bad.getResponse().getStatus());
    }

    @Test
    void assignmentRevokesSessionsAndValidatesLab() throws Exception {
        String username = PREFIX + "assign";
        long id = createUser(username, "USER");
        Login target = login(username, PASSWORD);
        assertEquals(200, target.status);

        // 改成资产管理员但没给实验室 → 422
        MvcResult missingLab = putJson("/api/v1/users/" + id + "/assignment", "{\"role\":\"ASSET_ADMIN\"}");
        assertEquals(422, missingLab.getResponse().getStatus());

        MvcResult assigned = putJson("/api/v1/users/" + id + "/assignment",
                "{\"role\":\"ASSET_ADMIN\",\"labId\":\"" + labId + "\"}");
        assertEquals(200, assigned.getResponse().getStatus());
        assertEquals("ASSET_ADMIN", json.readTree(assigned.getResponse().getContentAsString()).path("data").path("role").asText());

        // 角色变了，旧会话必须失效
        assertEquals(401, meStatus(target.token));
        assertEquals(2L, userMapper.selectById(id).getAuthVersion());
    }

    @Test
    void lastSystemAdminCannotBeDisabledDemotedOrDeleted() throws Exception {
        // 当前只有我们把其他人停用后的这一个启用系统管理员
        MvcResult disable = putJson("/api/v1/users/" + adminId + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals(409, disable.getResponse().getStatus());
        assertEquals("LAST_SYSTEM_ADMIN", code(disable));

        MvcResult demote = putJson("/api/v1/users/" + adminId + "/assignment", "{\"role\":\"USER\"}");
        assertEquals(409, demote.getResponse().getStatus());
        assertEquals("LAST_SYSTEM_ADMIN", code(demote));

        MvcResult del = deleteJson("/api/v1/users/" + adminId);
        assertEquals(409, del.getResponse().getStatus());
        assertEquals("LAST_SYSTEM_ADMIN", code(del));

        // 有第二名启用系统管理员后，第一名可以停用
        long second = createUser(PREFIX + "admin2", "SYSTEM_ADMIN");
        MvcResult ok = putJson("/api/v1/users/" + adminId + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals(200, ok.getResponse().getStatus());
        assertEquals("DISABLED", json.readTree(ok.getResponse().getContentAsString()).path("data").path("status").asText());
        assertEquals(401, meStatus(adminToken), "停用后自己的会话也该失效");
    }

    @Test
    void deleteWithoutReferenceWorks() throws Exception {
        long id = createUser(PREFIX + "delok", "USER");
        MvcResult deleted = deleteJson("/api/v1/users/" + id);
        assertEquals(200, deleted.getResponse().getStatus());
        assertEquals(404, getJson("/api/v1/users/" + id).getResponse().getStatus());

        MvcResult again = deleteJson("/api/v1/users/" + id);
        assertEquals(404, again.getResponse().getStatus(), "重复删除应 404，而不是成功");
    }

    @Test
    void deleteWithReferenceIsRejected() throws Exception {
        long id = createUser(PREFIX + "delref", "USER");
        // 让这个人在 sys_lab.responsible_user_id 上有引用
        jdbc.update("UPDATE sys_lab SET responsible_user_id = ? WHERE id = ?", id, labId);
        try {
            MvcResult rejected = deleteJson("/api/v1/users/" + id);
            assertEquals(409, rejected.getResponse().getStatus());
            assertEquals("REFERENCE_EXISTS", code(rejected));
            assertTrue(userMapper.selectById(id) != null, "被拒后人员应仍在");
        } finally {
            jdbc.update("UPDATE sys_lab SET responsible_user_id = NULL WHERE id = ?", labId);
        }
    }

    @Test
    void disabledUserCannotLogin() throws Exception {
        String username = PREFIX + "dis";
        long id = createUser(username, "USER");
        Login before = login(username, PASSWORD);
        assertEquals(200, before.status);

        MvcResult disabled = putJson("/api/v1/users/" + id + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals(200, disabled.getResponse().getStatus());
        assertEquals(401, meStatus(before.token));
        assertEquals(401, login(username, PASSWORD).status);

        // 重新启用后可以登录
        assertEquals(200, putJson("/api/v1/users/" + id + "/status", "{\"status\":\"ENABLED\"}").getResponse().getStatus());
        assertEquals(200, login(username, PASSWORD).status);
    }

    @Test
    void resetPasswordRevokesOldCredential() throws Exception {
        String username = PREFIX + "reset";
        long id = createUser(username, "USER");
        Login before = login(username, PASSWORD);
        assertEquals(200, before.status);

        MvcResult reset = postJson("/api/v1/users/" + id + "/reset-password", "{\"newPassword\":\"ResetPassw0rd!9\"}");
        assertEquals(200, reset.getResponse().getStatus());

        assertEquals(401, meStatus(before.token));
        assertEquals(401, login(username, PASSWORD).status);
        assertEquals(200, login(username, "ResetPassw0rd!9").status);
    }

    @Test
    void optionsAreScopedToOwnLabForAssetAdmin() throws Exception {
        String username = PREFIX + "asset";
        long id = createUser(username, "USER");
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, id);
        Login asset = login(username, PASSWORD);
        assertEquals(200, asset.status);

        // 资产管理员统筹全校，可不传 labId 查全校人员选项，按不存在的 labId 过滤返回空列表
        MvcResult allRes = mvc.perform(get("/api/v1/users/options")
                        .cookie(new Cookie(AuthCookies.SESSION, asset.token)))
                .andReturn();
        assertEquals(200, allRes.getResponse().getStatus());
        JsonNode allItems = json.readTree(allRes.getResponse().getContentAsString()).path("data").path("items");
        assertTrue(allItems.size() >= 1, "全校选项列表不应为空");

        MvcResult emptyRes = mvc.perform(get("/api/v1/users/options?labId=999999")
                        .cookie(new Cookie(AuthCookies.SESSION, asset.token)))
                .andReturn();
        assertEquals(200, emptyRes.getResponse().getStatus());
        assertEquals(0, json.readTree(emptyRes.getResponse().getContentAsString()).path("data").path("items").size());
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

    private int meStatus(String token) throws Exception {
        return mvc.perform(get("/api/v1/auth/me").cookie(new Cookie(AuthCookies.SESSION, token)))
                .andReturn().getResponse().getStatus();
    }

    private long createUser(String username, String role) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"用例 " + role
                + "\",\"role\":\"" + role + "\""
                + ("SYSTEM_ADMIN".equals(role) ? "" : ",\"labId\":\"" + labId + "\"") + "}";
        MvcResult r = postJson("/api/v1/users", body);
        assertEquals(200, r.getResponse().getStatus(), "创建失败: " + r.getResponse().getContentAsString());
        return json.readTree(r.getResponse().getContentAsString()).path("data").path("id").asLong();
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
