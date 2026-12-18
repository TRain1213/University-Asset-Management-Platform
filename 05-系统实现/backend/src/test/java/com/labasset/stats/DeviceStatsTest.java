package com.labasset.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S39 本机真库核对：设备六桶互斥与 COUNT，且每个数字可下钻对回原始设备。
 *
 * <p>类名故意不以 {@code Test} 结尾；显式执行：
 * {@code mvn -B test -Dtest=DeviceStatsTest -Dsurefire.failIfNoSpecifiedTests=false}。
 *
 * <p>对应施工单自检：每个统计数字可下钻列出对应原始设备记录，条数与数字一致。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class DeviceStatsTest {

    private static final String PREFIX = "s39check.";
    private static final String CODE = "S39C-";
    private static final String MODEL = "S39C-M1";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S39Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long labId;
    private long categoryId;
    private long modelId;
    private long adminId;
    private Login admin;

    /** 六台设备：六桶各一台。 */
    private long available;
    private long repairing;
    private long borrowed;
    private long borrowedRepairing;
    private long returnPending;
    private long returnPendingRepairing;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        admin = registerAs(PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", labId);
        adminId = admin.userId;

        modelId = createModel();
        available = createDevice("A1", "S39 空闲设备");
        repairing = createDevice("R1", "S39 维修设备");
        borrowed = createDevice("B1", "S39 借用设备");
        borrowedRepairing = createDevice("BR1", "S39 借用且维修");
        returnPending = createDevice("P1", "S39 待确认归还");
        returnPendingRepairing = createDevice("PR1", "S39 待确认归还且维修");

        // REPAIRING 桶：restrict_flag = 1
        jdbc.update("UPDATE asset_device SET restrict_flag = 1 WHERE id IN (?, ?, ?)",
                repairing, borrowedRepairing, returnPendingRepairing);
        // BORROWED 桶
        borrow(borrowed, false);
        // BORROWED_REPAIRING 桶
        borrow(borrowedRepairing, false);
        // RETURN_PENDING 桶
        borrow(returnPending, true);
        // RETURN_PENDING_REPAIRING 桶
        borrow(returnPendingRepairing, true);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE r FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?",
                CODE + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id WHERE d.asset_no LIKE ?",
                CODE + "%");
        jdbc.update("DELETE a FROM device_apply a WHERE a.apply_no LIKE ?", "S39A-%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?",
                CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code = ?", MODEL);
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)",
                PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
    }

    @Test
    void sixBucketsAreMutuallyExclusiveAndSumToTotal() throws Exception {
        JsonNode stats = getJson(admin, "/api/v1/stats/devices");
        Map<String, Long> counts = bucketCounts(stats);

        assertEquals(6, stats.path("buckets").size(), "契约固定六桶");
        assertEquals(1, counts.get("AVAILABLE"), "空闲桶只有那台空闲设备");
        assertEquals(1, counts.get("REPAIRING"), "维修桶只有 restrict_flag 那台");
        assertEquals(1, counts.get("BORROWED"), "借用桶一件");
        assertEquals(1, counts.get("BORROWED_REPAIRING"), "借用且维修一件");
        assertEquals(1, counts.get("RETURN_PENDING"), "待确认归还一件");
        assertEquals(1, counts.get("RETURN_PENDING_REPAIRING"), "待确认归还且维修一件");

        long total = stats.path("total").asLong();
        assertEquals(6, total, "六桶之和 = 设备总数");
        assertEquals(total, counts.values().stream().mapToLong(Long::longValue).sum(), "SUM(count) 必须等于 total");
        assertTrue(!stats.path("asOf").asText().isBlank(), "要带统计时刻");
    }

    @Test
    void everyBucketDrillsDownToTheSameDevices() throws Exception {
        JsonNode stats = getJson(admin, "/api/v1/stats/devices");
        for (JsonNode bucket : stats.path("buckets")) {
            String status = bucket.path("displayStatus").asText();
            long count = bucket.path("count").asLong();
            assertEquals("/api/v1/devices", bucket.path("drilldownPath").asText(), "下钻复用设备列表接口");

            JsonNode drill = getJson(admin, "/api/v1/devices", "displayStatus", status, "size", "100");
            assertEquals(count, drill.path("total").asLong(), "下钻条数必须等于桶值：" + status);
            assertEquals(count, drill.path("items").size(), "下钻列表条数与 total 一致：" + status);
            for (JsonNode item : drill.path("items")) {
                assertEquals(status, item.path("displayStatus").asText(), "下钻出来的设备都在这个桶里");
            }
        }
    }

    @Test
    void filtersNarrowTheDistribution() throws Exception {
        // 只统计借用相关的两台（按类别无法区分，这里用实验室过滤 + 另一间实验室的空分布来验）
        JsonNode byLab = getJson(admin, "/api/v1/stats/devices", "labId", String.valueOf(labId));
        assertEquals(6, byLab.path("total").asLong(), "本 lab 六台");

        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, ?, 1)", "S39C-LAB2", "S39 第二实验室");
        long otherLab = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, "S39C-LAB2");
        JsonNode empty = getJson(admin, "/api/v1/stats/devices", "labId", String.valueOf(otherLab));
        assertEquals(0, empty.path("total").asLong(), "别的实验室没有设备时六桶全 0");
        assertEquals(6, empty.path("buckets").size(), "即使全 0 也返回六个桶");
        jdbc.update("DELETE FROM sys_lab WHERE id = ?", otherLab);

        assertEquals(422, getRaw(admin, "/api/v1/stats/devices", "labId", "abc").getResponse().getStatus(),
                "非法 labId 422");
    }

    @Test
    void roleRulesMatchContract() throws Exception {
        Login user = registerAs(PREFIX + "user" + UUID.randomUUID().toString().substring(0, 4), "USER", labId);
        assertEquals(403, getRaw(user, "/api/v1/stats/devices").getResponse().getStatus(), "使用人员没有设备统计");

        Login sys = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertEquals(403, getRaw(sys, "/api/v1/stats/devices").getResponse().getStatus(), "系统管理员没有设备统计权限");

        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S39 另实验室', 1)", CODE + "LAB9");
        long otherLab = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB9");
        Login otherAdmin = registerAs(PREFIX + "adm" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLab);
        JsonNode adminStats = getJson(otherAdmin, "/api/v1/stats/devices");
        assertEquals(6, adminStats.path("total").asLong(), "绑定在别的实验室的资产管理员仍能看到全校 6 台设备");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE lab_id = ?)", otherLab);
        jdbc.update("DELETE FROM sys_user WHERE lab_id = ?", otherLab);
        jdbc.update("DELETE FROM sys_lab WHERE id = ?", otherLab);
    }

    // ---- 夹具 ----

    private Map<String, Long> bucketCounts(JsonNode stats) {
        Map<String, Long> map = new HashMap<>();
        for (JsonNode bucket : stats.path("buckets")) {
            map.put(bucket.path("displayStatus").asText(), bucket.path("count").asLong());
        }
        return map;
    }

    private long createModel() throws Exception {
        String body = "{\"code\":\"" + MODEL + "\",\"name\":\"S39 型号\",\"deviceCategoryId\":\"" + categoryId + "\"}";
        MvcResult result = write(admin, "/api/v1/device-models", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private long createDevice(String suffix, String name) throws Exception {
        String assetNo = CODE + suffix;
        String body = "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + name + "\",\"deviceModelId\":\"" + modelId + "\"}";
        MvcResult result = write(admin, "/api/v1/devices", body);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    /** 直接造一张已审核的申请 + 明细，再挂一条有效借用；pendingReturn=true 时再插一条 PENDING 归还。 */
    private void borrow(long deviceId, boolean pendingReturn) {
        String applyNo = "S39A-" + deviceId;
        jdbc.update("INSERT INTO device_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, "
                        + "lab_name_snapshot, purpose, status, submitted_at, expected_return_at) "
                        + "VALUES (?, ?, ?, ?, ?, 'S39 统计夹具', 'APPROVED', UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 3 DAY))",
                applyNo, adminId, labId, "S39 申请人", "S39 实验室");
        long applyId = jdbc.queryForObject("SELECT id FROM device_apply WHERE apply_no = ?", Long.class, applyNo);
        jdbc.update("INSERT INTO device_apply_item (device_apply_id, line_no, asset_device_id, asset_no_snapshot, "
                        + "device_name_snapshot, model_name_snapshot, category_name_snapshot) VALUES (?, 1, ?, ?, ?, ?, ?)",
                applyId, deviceId, CODE + "TMP", "S39 设备", "S39 型号", "S39 类别");
        long itemId = jdbc.queryForObject(
                "SELECT id FROM device_apply_item WHERE device_apply_id = ?", Long.class, applyId);
        jdbc.update("INSERT INTO asset_borrow (device_apply_item_id, asset_device_id, borrower_id, borrowed_by, "
                        + "borrowed_at, due_at) VALUES (?, ?, ?, ?, UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 3 DAY))",
                itemId, deviceId, adminId, adminId);
        if (pendingReturn) {
            long borrowId = jdbc.queryForObject(
                    "SELECT id FROM asset_borrow WHERE device_apply_item_id = ?", Long.class, itemId);
            jdbc.update("INSERT INTO device_return (borrow_id, returned_by, submitted_at, status, condition_note) "
                    + "VALUES (?, ?, UTC_TIMESTAMP(6), 'PENDING', 'S39 归还夹具')", borrowId, adminId);
        }
    }

    private MvcResult write(Login who, String path, String body) throws Exception {
        return mvc.perform(post(path)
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
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private MvcResult getRaw(Login who, String path, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path).cookie(new Cookie(AuthCookies.SESSION, who.token));
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return mvc.perform(builder).andReturn();
    }

    private Login registerAs(String username, String role, Long lab) throws Exception {
        long id = Long.parseLong(authService.register(username, PASSWORD, "S39 账号", null).id());
        jdbc.update("UPDATE sys_user SET role = ?, lab_id = ? WHERE id = ?", role, lab, id);
        Login login = login(username, PASSWORD);
        assertEquals(200, login.status);
        return new Login(login.status, login.token, login.csrf, id);
    }

    private Login login(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
        Cookie session = result.getResponse().getCookie(AuthCookies.SESSION);
        if (session == null || result.getResponse().getStatus() != 200) {
            return new Login(result.getResponse().getStatus(), null, null, 0);
        }
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        return new Login(200, session.getValue(), data.path("csrfToken").asText(), data.path("id").asLong());
    }

    private record Login(int status, String token, String csrf, long userId) {
    }
}