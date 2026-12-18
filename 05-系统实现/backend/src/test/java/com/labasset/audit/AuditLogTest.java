package com.labasset.audit;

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

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S17 权限变更留痕（不叫 *Test，默认不跑）。
 *
 * 要证明四件事：
 * 1. 新增、角色变更、停用、删除各写且只写一条留痕，前后值对得上；
 * 2. 名字存的是快照——之后改名不影响已经写下的记录；
 * 3. 删除之后日志还在，而且还能按对象 ID 检索到；
 * 4. 查询接口只给脱敏投影：没有 before/after，资产管理员看不到人员事件，使用人员根本调不通。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AuditLogTest {

    private static final String PREFIX = "s17check.";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S17Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private String adminToken;
    private String adminCsrf;
    private String labId;

    @BeforeEach
    void setUp() throws Exception {
        String username = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        long adminId = Long.valueOf(authService.register(username, PASSWORD, "S17 系统管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'SYSTEM_ADMIN' WHERE id = ?", adminId);
        Login login = login(username, PASSWORD);
        assertEquals(200, login.status);
        adminToken = login.token;
        adminCsrf = login.csrf;
        labId = String.valueOf(jdbc.queryForObject(
                "SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class));
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM biz_log WHERE object_type = 'USER' AND object_label_snapshot LIKE ?", "S17 留痕%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        // 被删的目标账号（对象）也要按名字兜底清一次，防止用例失败时留残渣
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE 's17target%')");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE 's17target%')");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE 's17target%'");
    }

    @Test
    void fourOperationsWriteFourTraces() throws Exception {
        String username = "s17target" + UUID.randomUUID().toString().substring(0, 4);

        // 1. 新增
        MvcResult created = postJson("/api/v1/users", "{\"username\":\"" + username
                + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"S17 留痕甲\",\"role\":\"USER\"}");
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        long targetId = json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 2. 角色变更（USER → ASSET_ADMIN 并挂实验室）
        MvcResult assigned = putJson("/api/v1/users/" + targetId + "/assignment",
                "{\"role\":\"ASSET_ADMIN\",\"labId\":\"" + labId + "\"}");
        assertEquals(200, assigned.getResponse().getStatus(), assigned.getResponse().getContentAsString());

        // 3. 停用
        MvcResult disabled = putJson("/api/v1/users/" + targetId + "/status", "{\"status\":\"DISABLED\"}");
        assertEquals(200, disabled.getResponse().getStatus(), disabled.getResponse().getContentAsString());

        // 3.5 改名：之后再看第一条留痕，名字必须是当时的快照
        assertEquals(200, putJson("/api/v1/users/" + targetId, "{\"name\":\"S17 留痕甲改名后\"}")
                .getResponse().getStatus());

        List<Map<String, Object>> rows = traces(targetId);
        assertEquals(3, rows.size(), "新增/角色变更/停用应各有一条");

        Map<String, Object> createdRow = rows.get(0);
        assertEquals("USER_CREATED", createdRow.get("action"));
        assertEquals("USER", createdRow.get("resourceType"));
        assertEquals("S17 留痕甲（" + username + "）", createdRow.get("label"));
        assertTrue(String.valueOf(createdRow.get("actorName")).startsWith("S17 系统管理员"));
        JsonNode createdDetail = json.readTree(String.valueOf(createdRow.get("detail")));
        assertTrue(createdDetail.path("before").isEmpty(), "新增没有 before");
        assertEquals(username, createdDetail.path("after").path("username").asText());
        assertEquals("USER", createdDetail.path("after").path("role").asText());
        assertEquals("ENABLED", createdDetail.path("after").path("status").asText());
        assertFalse(createdDetail.path("requestId").asText().isBlank(), "要记下本次请求号");

        Map<String, Object> assignedRow = rows.get(1);
        assertEquals("USER_ASSIGNMENT_CHANGED", assignedRow.get("action"));
        JsonNode assignDetail = json.readTree(String.valueOf(assignedRow.get("detail")));
        assertEquals("USER", assignDetail.path("before").path("role").asText());
        assertEquals("ASSET_ADMIN", assignDetail.path("after").path("role").asText());
        assertEquals(labId, assignDetail.path("after").path("labId").asText());

        Map<String, Object> statusRow = rows.get(2);
        assertEquals("USER_STATUS_CHANGED", statusRow.get("action"));
        JsonNode statusDetail = json.readTree(String.valueOf(statusRow.get("detail")));
        assertEquals("ENABLED", statusDetail.path("before").path("status").asText());
        assertEquals("DISABLED", statusDetail.path("after").path("status").asText());

        // 4. 删除
        assertEquals(200, deleteJson("/api/v1/users/" + targetId).getResponse().getStatus());
        rows = traces(targetId);
        assertEquals(4, rows.size(), "删除后应有第四条，且前三条不丢");
        Map<String, Object> deletedRow = rows.get(3);
        assertEquals("USER_DELETED", deletedRow.get("action"));
        JsonNode deleteDetail = json.readTree(String.valueOf(deletedRow.get("detail")));
        assertEquals(username, deleteDetail.path("before").path("username").asText());
        assertEquals("ASSET_ADMIN", deleteDetail.path("before").path("role").asText());
        assertTrue(deleteDetail.path("after").isEmpty(), "删除没有 after");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM sys_user WHERE id = ?", Integer.class, targetId));
    }

    @Test
    void queryApiReturnsMaskedProjection() throws Exception {
        String username = "s17target" + UUID.randomUUID().toString().substring(0, 4);
        MvcResult created = postJson("/api/v1/users", "{\"username\":\"" + username
                + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"S17 留痕乙\",\"role\":\"USER\"}");
        long targetId = json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();

        String from = LocalDateTime.now(ZoneOffset.UTC).minusDays(1).toString() + "Z";
        String to = LocalDateTime.now(ZoneOffset.UTC).plusDays(1).toString() + "Z";
        MvcResult page = getJson("/api/v1/business-logs?page=1&size=20&startAt=" + from + "&endAt=" + to
                + "&resourceType=USER&resourceId=" + targetId);
        assertEquals(200, page.getResponse().getStatus(), page.getResponse().getContentAsString());
        JsonNode data = json.readTree(page.getResponse().getContentAsString()).path("data");
        assertTrue(data.path("total").asLong() >= 1);
        JsonNode item = data.path("items").get(0);
        assertEquals("USER_CREATED", item.path("action").asText());
        assertEquals(String.valueOf(targetId), item.path("resourceId").asText());
        assertTrue(item.path("summary").asText().contains("S17 留痕乙"));
        assertFalse(item.path("actor").path("name").asText().isBlank(), "操作人姓名不应为空");
        assertTrue(item.path("eventAt").asText().endsWith("Z"));
        // 投影里不能有 before/after
        assertFalse(item.has("before"), "投影不该带 before");
        assertFalse(item.has("after"), "投影不该带 after");
        assertFalse(item.path("summary").asText().contains("password"), "摘要不能带凭据");

        // 缺时间窗：400
        assertEquals(400, getJson("/api/v1/business-logs").getResponse().getStatus());
        // 时间窗反了：422
        assertEquals(422, getJson("/api/v1/business-logs?startAt=" + to + "&endAt=" + from)
                .getResponse().getStatus());
        // 未知资源类型：422
        assertEquals(422, getJson("/api/v1/business-logs?startAt=" + from + "&endAt=" + to + "&resourceType=NOPE")
                .getResponse().getStatus());
    }

    @Test
    void assetAdminCannotSeePersonEvents() throws Exception {
        String username = "s17target" + UUID.randomUUID().toString().substring(0, 4);
        postJson("/api/v1/users", "{\"username\":\"" + username
                + "\",\"password\":\"" + PASSWORD + "\",\"name\":\"S17 留痕丙\",\"role\":\"USER\"}");

        String asset = PREFIX + "asset" + UUID.randomUUID().toString().substring(0, 4);
        long assetId = Long.valueOf(authService.register(asset, PASSWORD, "S17 资产管理员", null).id());
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", Long.valueOf(labId), assetId);
        Login assetLogin = login(asset, PASSWORD);
        assertEquals(200, assetLogin.status);

        String from = LocalDateTime.now(ZoneOffset.UTC).minusDays(1).toString() + "Z";
        String to = LocalDateTime.now(ZoneOffset.UTC).plusDays(1).toString() + "Z";
        String path = "/api/v1/business-logs?startAt=" + from + "&endAt=" + to;

        MvcResult asAsset = mvc.perform(get(path).cookie(new Cookie(AuthCookies.SESSION, assetLogin.token))).andReturn();
        assertEquals(200, asAsset.getResponse().getStatus(), asAsset.getResponse().getContentAsString());
        long assetTotal = json.readTree(asAsset.getResponse().getContentAsString()).path("data").path("total").asLong();
        long systemTotal = json.readTree(getJson(path).getResponse().getContentAsString()).path("data").path("total").asLong();
        assertTrue(systemTotal >= 1, "系统管理员应能看到人员事件");
        // 只数「人员/权限事件」：库里可能有别的用例留下的分类/设备留痕，用 resourceType 过滤避免连带。
        MvcResult asAssetUsers = mvc.perform(get(path + "&resourceType=USER")
                .cookie(new Cookie(AuthCookies.SESSION, assetLogin.token))).andReturn();
        assertEquals(200, asAssetUsers.getResponse().getStatus(), asAssetUsers.getResponse().getContentAsString());
        long assetUserEvents = json.readTree(asAssetUsers.getResponse().getContentAsString()).path("data").path("total").asLong();
        assertEquals(0L, assetUserEvents, "资产管理员不可查看人员/权限事件");
        assertTrue(systemTotal > assetTotal, "系统管理员能看到人员事件，因此总数应严格大于资产管理员");

        // 使用人员无权
        String plain = PREFIX + "plain" + UUID.randomUUID().toString().substring(0, 4);
        authService.register(plain, PASSWORD, "S17 使用人员", null);
        Login plainLogin = login(plain, PASSWORD);
        assertEquals(403, mvc.perform(get(path).cookie(new Cookie(AuthCookies.SESSION, plainLogin.token)))
                .andReturn().getResponse().getStatus());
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

    private List<Map<String, Object>> traces(long targetId) {
        return jdbc.queryForList("SELECT id, action, object_type AS resourceType, object_label_snapshot AS label, "
                + "actor_name_snapshot AS actorName, detail_json AS detail, lab_id_snapshot AS labId "
                + "FROM biz_log WHERE object_type = 'USER' AND object_id = ? ORDER BY id", targetId);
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
}
