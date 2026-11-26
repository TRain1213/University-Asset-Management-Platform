package com.labasset.myrecord;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S41 本机真库核对：本人历史（API-092）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不碰真库；显式执行：
 * {@code mvn -B test -Dtest=S41MyRecordsLocalCheck -Dsurefire.failIfNoSpecifiedTests=false}。
 *
 * <p>对应施工单自检：本人历史不泄露他人记录；快照无死链接。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S41MyRecordsLocalCheck {

    private static final String PREFIX = "s41check.";
    private static final String CODE = "S41C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S41Passw0rd!1";
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long labId;
    private long deviceCategoryId;
    private long modelId;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        deviceCategoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        modelId = newModel(CODE + "MODEL");
    }

    @AfterEach
    void cleanup() {
        String users = "SELECT id FROM sys_user WHERE username LIKE '" + PREFIX + "%'";
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (" + users + ")");
        jdbc.update("DELETE FROM device_return WHERE returned_by IN (" + users + ") OR confirmed_by IN (" + users + ")");
        jdbc.update("DELETE FROM device_repair_record WHERE handled_by IN (" + users + ")");
        jdbc.update("DELETE FROM device_repair_report WHERE reporter_id IN (" + users + ")");
        jdbc.update("DELETE FROM asset_borrow WHERE borrower_id IN (" + users + ")");
        jdbc.update("DELETE FROM audit_record WHERE reviewer_id IN (" + users + ")");
        jdbc.update("DELETE dai FROM device_apply_item dai JOIN device_apply da ON da.id = dai.device_apply_id "
                + "WHERE da.applicant_id IN (" + users + ")");
        jdbc.update("DELETE FROM device_apply WHERE applicant_id IN (" + users + ")");
        jdbc.update("DELETE FROM ledger_entry WHERE asset_device_id IN "
                + "(SELECT id FROM asset_device WHERE asset_no LIKE ?)", CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (" + users + ")");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (" + users + ")");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void userSeesOwnBusinessChainOnly() throws Exception {
        Login userA = registerAs(PREFIX + "ua" + suffix(), "USER", labId);
        Login userB = registerAs(PREFIX + "ub" + suffix(), "USER", labId);
        Login admin = registerAs(PREFIX + "ad" + suffix(), "ASSET_ADMIN", labId);

        long applyA = submitApply(userA, newDevice(CODE + "A1"));
        approve(admin, applyA, "APPROVED");
        lend(admin, applyA);
        String borrowA = itemOf(admin, applyA).path("borrowId").asText();
        long returnA = registerReturn(userA, borrowA);
        confirm(admin, returnA);
        String applyANo = jdbc.queryForObject("SELECT apply_no FROM device_apply WHERE id = ?", String.class, applyA);

        long applyB = submitApply(userB, newDevice(CODE + "B1"));
        String applyBNo = jdbc.queryForObject("SELECT apply_no FROM device_apply WHERE id = ?", String.class, applyB);

        JsonNode page = getJson(userA, "/api/v1/me/records", "size", "50");
        Set<String> actions = new HashSet<>();
        Set<String> documents = new HashSet<>();
        for (JsonNode item : page.path("items")) {
            actions.add(item.path("action").asText());
            if (item.path("documentNo").isTextual()) {
                documents.add(item.path("documentNo").asText());
            }
            assertNull(item.path("beforeAfter").isNull() ? null : "x", "使用人员看不到变更前后值");
        }
        assertTrue(actions.contains("DEVICE_APPLY_SUBMITTED"), "提交要进本人历史：" + actions);
        assertTrue(actions.contains("DEVICE_APPLY_APPROVED"), "管理员审核也算本人业务链：" + actions);
        assertTrue(actions.contains("DEVICE_APPLY_LENT"));
        assertTrue(actions.contains("DEVICE_RETURN_REGISTERED"));
        assertTrue(actions.contains("DEVICE_RETURN_CONFIRMED"));
        assertTrue(documents.contains(applyANo), "本人单号要在：" + documents);
        assertFalse(documents.contains(applyBNo), "别人的单不能出现：" + documents);
    }

    @Test
    void ownerIdRejectedAndOtherUserChainHidden() throws Exception {
        Login userA = registerAs(PREFIX + "oa" + suffix(), "USER", labId);
        Login userB = registerAs(PREFIX + "ob" + suffix(), "USER", labId);
        Login admin = registerAs(PREFIX + "oad" + suffix(), "ASSET_ADMIN", labId);

        long applyB = submitApply(userB, newDevice(CODE + "OB1"));
        approve(admin, applyB, "APPROVED");
        long userBId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ?", Long.class,
                PREFIX + "ob" + "%");

        MvcResult widened = getRaw(userA, "/api/v1/me/records", "ownerId", String.valueOf(userBId));
        assertEquals(422, widened.getResponse().getStatus(), "不接受 ownerId，范围只由会话决定");

        JsonNode page = getJson(userA, "/api/v1/me/records", "size", "50");
        assertEquals(0, page.path("total").asLong(), "他人业务链一行都不该出现：" + page);
    }

    @Test
    void adminSeesOwnHandledEventsWithWhitelistOnly() throws Exception {
        Login userA = registerAs(PREFIX + "xa" + suffix(), "USER", labId);
        Login admin = registerAs(PREFIX + "xad" + suffix(), "ASSET_ADMIN", labId);
        Login otherAdmin = registerAs(PREFIX + "xod" + suffix(), "ASSET_ADMIN", otherLab());

        long apply = submitApply(userA, newDevice(CODE + "XA1"));
        approve(admin, apply, "APPROVED");

        JsonNode page = getJson(admin, "/api/v1/me/records", "size", "50", "recordType", "DEVICE_APPLY");
        assertTrue(page.path("total").asLong() >= 1, "办理人要看到自己审的单：" + page);
        JsonNode review = firstWithAction(page, "DEVICE_APPLY_APPROVED");
        assertNotNull(review, "应包含审核事件");
        assertEquals("APPROVED", review.path("displayState").asText());
        assertNotNull(review.path("detailPath").asText(), "源单还在，要给链接");
        assertTrue(review.path("detailPath").asText().startsWith("/api/v1/device-applications/"));
        boolean whitelisted = false;
        for (JsonNode change : review.path("beforeAfter")) {
            assertEquals("status", change.path("field").asText(), "只给白名单字段");
            whitelisted = true;
        }
        assertTrue(whitelisted, "管理员能看到状态前后值");

        JsonNode other = getJson(otherAdmin, "/api/v1/me/records", "size", "50", "recordType", "DEVICE_APPLY");
        assertEquals(0, other.path("total").asLong(), "别的实验室管理员看不到别人办的件：" + other);
    }

    @Test
    void systemAdminSeesOwnManagementEventsOnly() throws Exception {
        Login userA = registerAs(PREFIX + "sa" + suffix(), "USER", labId);
        Login admin = registerAs(PREFIX + "sad" + suffix(), "ASSET_ADMIN", labId);
        Login sys = registerAs(PREFIX + "sys" + suffix(), "SYSTEM_ADMIN", null);

        long apply = submitApply(userA, newDevice(CODE + "SA1"));
        approve(admin, apply, "APPROVED");

        String created = PREFIX + "made" + suffix();
        long madeId = createUserViaApi(sys, created);

        JsonNode page = getJson(sys, "/api/v1/me/records", "size", "50");
        Set<String> actions = new HashSet<>();
        for (JsonNode item : page.path("items")) {
            actions.add(item.path("action").asText());
        }
        assertTrue(actions.contains("USER_CREATED"), "自己建账号要留痕可查：" + actions);
        assertFalse(actions.contains("DEVICE_APPLY_APPROVED"), "没经手的业务事件不该出现：" + actions);

        JsonNode userRecord = firstWithAction(page, "USER_CREATED");
        assertEquals("USER", userRecord.path("recordType").asText());
        assertTrue(userRecord.path("sourceLabelSnapshot").asText().contains(created),
                "快照里要有被建的账号名：" + userRecord);

        jdbc.update("DELETE FROM sys_user WHERE id = ?", madeId);
    }

    @Test
    void deletedObjectKeepsSnapshotWithoutDeadLink() throws Exception {
        Login sys = registerAs(PREFIX + "del" + suffix(), "SYSTEM_ADMIN", null);
        String victim = PREFIX + "gone" + suffix();
        long victimId = createUserViaApi(sys, victim);

        MvcResult deleted = mvc.perform(delete("/api/v1/users/" + victimId)
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, sys.token))
                        .header("X-CSRF-Token", sys.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andReturn();
        assertEquals(200, deleted.getResponse().getStatus(), deleted.getResponse().getContentAsString());

        JsonNode page = getJson(sys, "/api/v1/me/records", "size", "50", "q", victim);
        assertTrue(page.path("total").asLong() >= 2, "建号与删号各一条：" + page);
        for (JsonNode item : page.path("items")) {
            assertTrue(item.path("sourceLabelSnapshot").asText().contains(victim),
                    "快照保留当时的账号名：" + item);
            assertTrue(item.path("detailPath").isNull(), "对象已删，不给死链接");
        }
    }

    @Test
    void filtersAndValidation() throws Exception {
        Login userA = registerAs(PREFIX + "fa" + suffix(), "USER", labId);
        Login admin = registerAs(PREFIX + "fad" + suffix(), "ASSET_ADMIN", labId);

        long apply = submitApply(userA, newDevice(CODE + "FA1"));
        approve(admin, apply, "APPROVED");
        String applyNo = jdbc.queryForObject("SELECT apply_no FROM device_apply WHERE id = ?", String.class, apply);

        JsonNode byKeyword = getJson(userA, "/api/v1/me/records", "q", applyNo);
        assertTrue(byKeyword.path("total").asLong() >= 1, "按单号能查到：" + byKeyword);

        JsonNode byType = getJson(userA, "/api/v1/me/records", "recordType", "DEVICE_APPLY");
        for (JsonNode item : byType.path("items")) {
            assertEquals("DEVICE_APPLY", item.path("recordType").asText());
        }

        JsonNode byAction = getJson(userA, "/api/v1/me/records", "action", "DEVICE_APPLY_SUBMITTED");
        assertEquals(1, byAction.path("total").asLong(), "这个账号只提过一单");
        assertEquals("DEVICE_APPLY_SUBMITTED", byAction.path("items").get(0).path("action").asText());

        String now = LocalDateTime.now(ZoneOffset.UTC).format(ISO);
        String past = LocalDateTime.now(ZoneOffset.UTC).minusDays(30).format(ISO);
        String pastEnd = LocalDateTime.now(ZoneOffset.UTC).minusDays(29).format(ISO);
        assertEquals(0, getJson(userA, "/api/v1/me/records", "startAt", past, "endAt", pastEnd)
                .path("total").asLong(), "过去窗口不该含今天的提交");
        assertTrue(getJson(userA, "/api/v1/me/records", "startAt", past, "endAt",
                LocalDateTime.now(ZoneOffset.UTC).plusDays(1).format(ISO)).path("total").asLong() >= 1);

        assertEquals(400, getRaw(userA, "/api/v1/me/records", "startAt", now).getResponse().getStatus(),
                "只给一半区间 400");
        assertEquals(422, getRaw(userA, "/api/v1/me/records", "startAt", now, "endAt", past).getResponse().getStatus(),
                "区间反了 422");
        assertEquals(422, getRaw(userA, "/api/v1/me/records", "recordType", "SECRET").getResponse().getStatus(),
                "未知类型 422");
        assertEquals(422, getRaw(userA, "/api/v1/me/records", "size", "101").getResponse().getStatus(),
                "size 超上限 422");

        JsonNode tiny = getJson(userA, "/api/v1/me/records", "size", "1");
        assertEquals(1, tiny.path("items").size());
        assertTrue(tiny.path("totalPages").asLong() >= 1);
    }

    // ---- 夹具 ----

    private long newModel(String code) throws Exception {
        Login sys = registerAs(PREFIX + "model" + suffix(), "ASSET_ADMIN", labId);
        String body = "{\"code\":\"" + code + "\",\"deviceCategoryId\":\"" + deviceCategoryId
                + "\",\"name\":\"S41 设备型号\",\"specification\":\"S41 规格\",\"manufacturer\":\"S41 厂商\"}";
        MvcResult result = write(sys, post("/api/v1/device-models"), body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(data(result).path("id").asText());
    }

    private long newDevice(String assetNo) throws Exception {
        Login admin = registerAs(PREFIX + "dev" + suffix(), "ASSET_ADMIN", labId);
        String body = "{\"assetNo\":\"" + assetNo + "\",\"name\":\"S41 设备\",\"deviceModelId\":\"" + modelId
                + "\",\"storageLocation\":\"S41 库房\"}";
        MvcResult result = write(admin, post("/api/v1/devices"), body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(data(result).path("id").asText());
    }

    private long submitApply(Login user, long deviceId) throws Exception {
        String body = "{\"deviceIds\":[\"" + deviceId + "\"],\"purpose\":\"S41 本人历史用例\","
                + "\"expectedReturnAt\":\"" + LocalDateTime.now(ZoneOffset.UTC).plusDays(7).format(ISO) + "\"}";
        MvcResult result = write(user, post("/api/v1/device-applications"), body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(data(result).path("id").asText());
    }

    private void approve(Login admin, long applyId, String decision) throws Exception {
        MvcResult result = write(admin, post("/api/v1/device-applications/" + applyId + "/review"),
                "{\"decision\":\"" + decision + "\",\"opinion\":\"S41 审核意见\"}");
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private void lend(Login admin, long applyId) throws Exception {
        MvcResult result = write(admin, post("/api/v1/device-applications/" + applyId + "/lend"), "{}");
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    private JsonNode itemOf(Login admin, long applyId) throws Exception {
        JsonNode detail = getJson(admin, "/api/v1/device-applications/" + applyId);
        return detail.path("items").get(0);
    }

    private long registerReturn(Login user, String borrowId) throws Exception {
        MvcResult result = write(user, post("/api/v1/device-returns"),
                "{\"borrowId\":\"" + borrowId + "\",\"conditionNote\":\"S41 归还：外观完好\"}");
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(data(result).path("id").asText());
    }

    private void confirm(Login admin, long returnId) throws Exception {
        MvcResult result = write(admin, post("/api/v1/device-returns/" + returnId + "/confirm"), "{}");
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
    }

    /** 走 API 建账号：只有经 API 的人员管理动作才会写 USER_CREATED 留痕。 */
    private long createUserViaApi(Login who, String username) throws Exception {
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD
                + "\",\"name\":\"" + username + "\",\"role\":\"USER\"}";
        MvcResult result = write(who, post("/api/v1/users"), body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return Long.parseLong(data(result).path("id").asText());
    }

    private long otherLab() {
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, ?, 1) ON DUPLICATE KEY UPDATE name = VALUES(name)",
                CODE + "OLAB", "S41 他实验室");
        return jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "OLAB");
    }

    private JsonNode firstWithAction(JsonNode page, String action) {
        for (JsonNode item : page.path("items")) {
            if (action.equals(item.path("action").asText())) {
                return item;
            }
        }
        return null;
    }

    private MvcResult write(Login who, MockHttpServletRequestBuilder builder, String body) throws Exception {
        return mvc.perform(builder
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private JsonNode getJson(Login who, String path, String... params) throws Exception {
        MvcResult result = getRaw(who, path, params);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return data(result);
    }

    private MvcResult getRaw(Login who, String path, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path).cookie(new Cookie(AuthCookies.SESSION, who.token));
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return mvc.perform(builder).andReturn();
    }

    private JsonNode data(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private Login registerAs(String username, String role, Long lab) throws Exception {
        long id = Long.parseLong(authService.register(username, PASSWORD, "S41 账号", null).id());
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
        JsonNode data = data(result);
        return new Login(200, session.getValue(), data.path("csrfToken").asText());
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 4);
    }

    private record Login(int status, String token, String csrf) {
    }
}