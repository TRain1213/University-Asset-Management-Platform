package com.labasset.device;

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

import java.util.List;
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
 * S18 设备登记核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明的四件事：
 * <ul>
 *   <li>登记是「设备 + 唯一台账」一个事务，重复资产编号被拒；</li>
 *   <li>展示态由事实推导（未结束借用、PENDING 归还、未闭合报修），筛选与分页 total 用同一套判定；</li>
 *   <li>有业务历史后型号冻结、设备删不掉；</li>
 *   <li>三类角色的数据范围：使用人员只看启用实验室，资产管理员看自己那一个，系统管理员全量只读。</li>
 * </ul>
 * 临时数据一律 `S18C-` / `s18check.` 前缀，结束按前缀清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S18DeviceLocalCheck {

    private static final String PREFIX = "s18check.";
    private static final String CODE = "S18C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S18Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private Login admin;
    private long labId;
    private long modelId;

    @BeforeEach
    void setUp() throws Exception {
        String username = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        long adminId = Long.valueOf(authService.register(username, PASSWORD, "S18 资产管理员", null).id());
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(username, PASSWORD);
        assertEquals(200, admin.status);

        // 设备必须挂型号，型号必须挂启用类别：用演示类别再造一个型号
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S18 测试型号', ?, 'S18 厂商', '规格 A', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");
    }

    @AfterEach
    void cleanup() {
        // 先删事实再删主数据：外键全是 RESTRICT，顺序反了会把自己的清理卡住
        jdbc.update("DELETE r FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE a FROM device_apply a WHERE a.apply_no LIKE ?", CODE + "%");
        jdbc.update("DELETE rr FROM device_repair_report rr JOIN asset_device d ON d.id = rr.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
    }

    @Test
    void createRegistersDeviceAndSingleLedger() throws Exception {
        MvcResult created = postJson("/api/v1/devices", createBody(CODE + "D1", "显微成像仪", "A 栋 301"));
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        JsonNode data = json.readTree(created.getResponse().getContentAsString()).path("data");

        assertEquals(CODE + "D1", data.path("assetNo").asText());
        assertEquals(String.valueOf(labId), data.path("labId").asText());
        assertEquals("演示实验室", data.path("labName").asText());
        assertEquals("S18 测试型号", data.path("modelName").asText());
        assertEquals("演示设备分类", data.path("categoryName").asText());
        assertEquals("NONE", data.path("borrowState").asText());
        assertFalse(data.path("repairRestricted").asBoolean());
        assertTrue(data.path("canBorrow").asBoolean());
        assertEquals("AVAILABLE", data.path("displayStatus").asText());
        assertTrue(data.path("createdAt").asText().endsWith("Z"));

        long deviceId = data.path("id").asLong();
        assertEquals(1, count("SELECT COUNT(*) FROM asset_device WHERE id = ?", deviceId));
        assertEquals(1, count("SELECT COUNT(*) FROM ledger_entry WHERE asset_device_id = ?", deviceId));
        assertEquals(0, ((Number) jdbc.queryForObject(
                "SELECT restrict_flag FROM asset_device WHERE id = ?", Integer.class, deviceId)).intValue());
    }

    @Test
    void duplicateAssetNoAndUnknownFieldsRejected() throws Exception {
        assertEquals(200, postJson("/api/v1/devices", createBody(CODE + "D2", "设备二", null)).getResponse().getStatus());
        assertEquals("DUPLICATE_IDENTIFIER", code(postJson("/api/v1/devices", createBody(CODE + "D2", "另一个名字", null))));

        // 请求里塞归属字段（labId/assetNo/restrictFlag/status）一律 422：白名单外字段直接拒
        MvcResult withLab = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "D3\",\"name\":\"夹带实验室\",\"deviceModelId\":\"1\",\"labId\":\"1\"}");
        assertEquals(422, withLab.getResponse().getStatus(), withLab.getResponse().getContentAsString());

        // 型号不存在 409、停用型号 422
        assertEquals("INVALID_REFERENCE", code(postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "D4\",\"name\":\"型号不存在\",\"deviceModelId\":\"999999999\"}")));
        jdbc.update("UPDATE sys_device_model SET enabled = 0 WHERE id = ?", modelId);
        assertEquals("VALIDATION_FAILED", code(postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "D5\",\"name\":\"型号停用\",\"deviceModelId\":\"" + modelId + "\"}")));
    }

    @Test
    void filtersCombineAndCountMatchesItems() throws Exception {
        assertEquals(200, postJson("/api/v1/devices", createBody(CODE + "F1", "离心机", "A 栋 101")).getResponse().getStatus());
        assertEquals(200, postJson("/api/v1/devices", createBody(CODE + "F2", "离心机备用", "A 栋 102")).getResponse().getStatus());
        assertEquals(200, postJson("/api/v1/devices", createBody(CODE + "F3", "培养箱", null)).getResponse().getStatus());

        // q 命中名称/编号，位置精确匹配
        assertEquals(List.of(CODE + "F1"), assetNosWith("q", CODE + "F1"));
        assertEquals(List.of(CODE + "F2"), assetNosWith("storageLocation", "A 栋 102"));
        assertEquals(2, assetNosWith("q", "离心机").size());
        // 组合筛选：型号 + 位置 + 可借
        assertEquals(1, assetNosWith("deviceModelId", String.valueOf(modelId),
                "storageLocation", "A 栋 101", "canBorrow", "true").size());
        // 位置为空的那台：API 给 null，前端显示「未维护」
        JsonNode empty = json.readTree(getJson("/api/v1/devices?q=" + CODE + "F3").getResponse().getContentAsString())
                .path("data").path("items").get(0);
        assertTrue(empty.path("storageLocation").isNull());

        // total 与 items 同源：故意把 size 调小，看翻页不重不漏
        JsonNode page1 = json.readTree(getJson("/api/v1/devices?q=" + CODE + "&size=2&page=1")
                .getResponse().getContentAsString()).path("data");
        JsonNode page2 = json.readTree(getJson("/api/v1/devices?q=" + CODE + "&size=2&page=2")
                .getResponse().getContentAsString()).path("data");
        assertEquals(3, page1.path("total").asLong());
        assertEquals(2, page1.path("items").size());
        assertEquals(1, page2.path("items").size());
        assertEquals(2, page1.path("totalPages").asLong());
    }

    @Test
    void borrowAndRepairDriveDisplayStatus() throws Exception {
        long deviceId = createDevice(CODE + "S1");
        assertEquals("AVAILABLE", displayStatus(deviceId));

        long applyItemId = insertApplyItem(deviceId, CODE + "S1");
        long borrowId = insertBorrow(applyItemId, deviceId);
        assertEquals("BORROWED", displayStatus(deviceId));
        JsonNode borrowed = device(deviceId);
        assertEquals("BORROWED", borrowed.path("borrowState").asText());
        assertFalse(borrowed.path("canBorrow").asBoolean());

        // 提了归还单但还没确认：RETURN_PENDING，仍算在借
        jdbc.update("INSERT INTO device_return (borrow_id, returned_by, submitted_at, status, condition_note) "
                + "VALUES (?, ?, UTC_TIMESTAMP(6), 'PENDING', '外观完好')", borrowId,
                jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ? ORDER BY id LIMIT 1", Long.class, PREFIX + "%"));
        assertEquals("RETURN_PENDING", displayStatus(deviceId));

        // 报修一开（REPORTED）就是维修受限：两个事实叠加成 _REPAIRING 后缀
        long reportId = insertReport(deviceId, CODE + "S1");
        assertEquals("RETURN_PENDING_REPAIRING", displayStatus(deviceId));
        assertTrue(device(deviceId).path("repairRestricted").asBoolean());

        // 筛选口径与展示态一致
        assertEquals(1, assetNos("/api/v1/devices?q=" + CODE + "S1&displayStatus=RETURN_PENDING_REPAIRING").size());
        assertEquals(0, assetNos("/api/v1/devices?q=" + CODE + "S1&displayStatus=AVAILABLE").size());
        assertEquals(1, assetNos("/api/v1/devices?q=" + CODE + "S1&canBorrow=false").size());
        assertEquals(0, assetNos("/api/v1/devices?q=" + CODE + "S1&canBorrow=true").size());

        // 归还确认 + 报修闭合 → 回到 AVAILABLE
        jdbc.update("UPDATE device_return SET status = 'CONFIRMED', confirmed_by = returned_by, confirmed_at = UTC_TIMESTAMP(6) WHERE borrow_id = ?", borrowId);
        jdbc.update("UPDATE asset_borrow SET ended_at = UTC_TIMESTAMP(6) WHERE id = ?", borrowId);
        jdbc.update("UPDATE device_repair_report SET status = 'COMPLETED', closed_at = UTC_TIMESTAMP(6) WHERE id = ?", reportId);
        assertEquals("AVAILABLE", displayStatus(deviceId));
        assertTrue(device(deviceId).path("canBorrow").asBoolean());

        // 实验室停用只让 canBorrow 变 false，不新增第七个桶
        jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", labId);
        JsonNode disabledLab = device(deviceId);
        assertEquals("AVAILABLE", disabledLab.path("displayStatus").asText());
        assertFalse(disabledLab.path("canBorrow").asBoolean());
        jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", labId);
    }

    @Test
    void historyFreezesModelAndBlocksDelete() throws Exception {
        long deviceId = createDevice(CODE + "H1");
        long reportId = insertReport(deviceId, CODE + "H1");

        // 未闭合报修：删不掉
        assertEquals("STATE_CONFLICT", code(deleteJson("/api/v1/devices/" + deviceId)));

        // 有报修历史：型号冻结，改名可以
        long otherModel = anotherModel();
        assertEquals("IMMUTABLE_HISTORY", code(putJson("/api/v1/devices/" + deviceId,
                "{\"name\":\"" + CODE + "H1 改名\",\"deviceModelId\":\"" + otherModel + "\"}")));
        MvcResult renamed = putJson("/api/v1/devices/" + deviceId,
                "{\"name\":\"" + CODE + "H1 改名\",\"deviceModelId\":\"" + modelId + "\",\"storageLocation\":\"B 栋 202\"}");
        assertEquals(200, renamed.getResponse().getStatus(), renamed.getResponse().getContentAsString());
        JsonNode after = json.readTree(renamed.getResponse().getContentAsString()).path("data");
        assertEquals(CODE + "H1 改名", after.path("name").asText());
        assertEquals("B 栋 202", after.path("storageLocation").asText());
        // 改主数据不碰状态：报修还没闭合，展示态必须还是 REPAIRING
        assertEquals("REPAIRING", after.path("displayStatus").asText());
        assertTrue(after.path("repairRestricted").asBoolean());
        assertFalse(after.path("canBorrow").asBoolean());

        // 闭合报修后：仍因有历史不能删；没有历史的另一台可以连同台账一起删
        jdbc.update("UPDATE device_repair_report SET status = 'COMPLETED', closed_at = UTC_TIMESTAMP(6) WHERE id = ?", reportId);
        assertEquals("REFERENCE_EXISTS", code(deleteJson("/api/v1/devices/" + deviceId)));

        long fresh = createDevice(CODE + "H2");
        assertEquals(1, count("SELECT COUNT(*) FROM ledger_entry WHERE asset_device_id = ?", fresh));
        assertEquals(200, deleteJson("/api/v1/devices/" + fresh).getResponse().getStatus());
        assertEquals(0, count("SELECT COUNT(*) FROM asset_device WHERE id = ?", fresh));
        assertEquals(0, count("SELECT COUNT(*) FROM ledger_entry WHERE asset_device_id = ?", fresh));
    }

    @Test
    void roleScopesMatchContract() throws Exception {
        long ownDevice = createDevice(CODE + "R1");

        // 另一个实验室（启用）与一个停用实验室，各放一台设备
        long otherLab = insertLab(CODE + "LAB2", 1);
        long disabledLab = insertLab(CODE + "LAB3", 0);
        long otherDevice = insertDeviceRaw(CODE + "R2", otherLab);
        long hiddenDevice = insertDeviceRaw(CODE + "R3", disabledLab);

        // 资产管理员：别人的实验室 404，自己的 200
        assertEquals(404, getJson("/api/v1/devices/" + otherDevice).getResponse().getStatus());
        assertEquals(200, getJson("/api/v1/devices/" + ownDevice).getResponse().getStatus());

        // 使用人员：只看到启用实验室的公开目录，且不能登记
        Login user = registerAs(PREFIX + "user" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        List<String> visible = assetNosAs(user, "/api/v1/devices?q=" + CODE + "R&size=50");
        assertTrue(visible.contains(CODE + "R1"));
        assertTrue(visible.contains(CODE + "R2"));
        assertFalse(visible.contains(CODE + "R3"));
        assertEquals(404, getJsonAs(user, "/api/v1/devices/" + hiddenDevice).getResponse().getStatus());
        assertEquals(403, postJsonAs(user, "/api/v1/devices", createBody(CODE + "R4", "使用人员越权", null)).getResponse().getStatus());

        // 系统管理员：全量只读（含停用实验室），但不能写
        Login sysAdmin = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
        assertTrue(assetNosAs(sysAdmin, "/api/v1/devices?q=" + CODE + "R&size=50").contains(CODE + "R3"));
        assertEquals(200, getJsonAs(sysAdmin, "/api/v1/devices/" + hiddenDevice).getResponse().getStatus());
        assertEquals(403, postJsonAs(sysAdmin, "/api/v1/devices", createBody(CODE + "R5", "系统管理员越权", null)).getResponse().getStatus());
        assertEquals(403, deleteJsonAs(sysAdmin, "/api/v1/devices/" + ownDevice).getResponse().getStatus());
    }

    // ---------- 造数 ----------

    private long createDevice(String assetNo) throws Exception {
        MvcResult created = postJson("/api/v1/devices", createBody(assetNo, "S18 设备", null));
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private String createBody(String assetNo, String name, String location) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"assetNo\":\"").append(assetNo).append("\",\"name\":\"").append(name)
                .append("\",\"deviceModelId\":\"").append(modelId).append('"');
        if (location != null) {
            sb.append(",\"storageLocation\":\"").append(location).append('"');
        }
        return sb.append('}').toString();
    }

    private long anotherModel() {
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S18 备选型号', ?, 'S18 厂商', '规格 B', 1, ?)",
                CODE + "MODEL2", categoryId, jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ? LIMIT 1", Long.class, PREFIX + "%"));
        return jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL2");
    }

    private long insertLab(String code, int enabled) {
        jdbc.update("INSERT INTO sys_lab (lab_code, name, location, enabled, remark) VALUES (?, ?, 'S18 楼', ?, 'S18 临时')",
                code, "S18 实验室 " + code, enabled);
        return jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, code);
    }

    private long insertDeviceRaw(String assetNo, long targetLab) {
        jdbc.update("INSERT INTO asset_device (asset_no, name, lab_id, device_model_id, restrict_flag, created_by) "
                + "VALUES (?, 'S18 直插设备', ?, ?, 0, ?)", assetNo, targetLab, modelId,
                jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ? LIMIT 1", Long.class, PREFIX + "%"));
        long id = jdbc.queryForObject("SELECT id FROM asset_device WHERE asset_no = ?", Long.class, assetNo);
        jdbc.update("INSERT INTO ledger_entry (asset_device_id, maintained_by, maintained_at, remark) VALUES (?, ?, UTC_TIMESTAMP(6), '直插')",
                id, jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ? LIMIT 1", Long.class, PREFIX + "%"));
        return id;
    }

    private long insertApplyItem(long deviceId, String assetNo) {
        long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ? LIMIT 1", Long.class, PREFIX + "%");
        jdbc.update("INSERT INTO device_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, "
                + "purpose, status, submitted_at, expected_return_at) VALUES (?, ?, ?, 'S18 申请人', '演示实验室', "
                + "'核对用', 'APPROVED', UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 7 DAY))",
                CODE + "A-" + assetNo, adminId, labId);
        long applyId = jdbc.queryForObject("SELECT id FROM device_apply WHERE apply_no = ?", Long.class, CODE + "A-" + assetNo);
        jdbc.update("INSERT INTO device_apply_item (device_apply_id, line_no, asset_device_id, asset_no_snapshot, "
                + "device_name_snapshot, model_name_snapshot, category_name_snapshot) VALUES (?, 1, ?, ?, 'S18 设备', 'S18 测试型号', '演示设备分类')",
                applyId, deviceId, assetNo);
        return jdbc.queryForObject("SELECT id FROM device_apply_item WHERE device_apply_id = ?", Long.class, applyId);
    }

    private long insertBorrow(long applyItemId, long deviceId) {
        long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ? LIMIT 1", Long.class, PREFIX + "%");
        jdbc.update("INSERT INTO asset_borrow (device_apply_item_id, asset_device_id, borrower_id, borrowed_by, borrowed_at, due_at) "
                + "VALUES (?, ?, ?, ?, UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 7 DAY))",
                applyItemId, deviceId, adminId, adminId);
        return jdbc.queryForObject("SELECT id FROM asset_borrow WHERE asset_device_id = ? ORDER BY id DESC LIMIT 1",
                Long.class, deviceId);
    }

    private long insertReport(long deviceId, String assetNo) {
        long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ? LIMIT 1", Long.class, PREFIX + "%");
        jdbc.update("INSERT INTO device_repair_report (report_no, asset_device_id, lab_id, reporter_id, device_name_snapshot, "
                + "lab_name_snapshot, fault_description, reported_at, status) VALUES (?, ?, ?, ?, 'S18 设备', '演示实验室', "
                + "'镜头模糊', UTC_TIMESTAMP(6), 'REPORTED')", CODE + "RP-" + assetNo, deviceId, labId, adminId);
        return jdbc.queryForObject("SELECT id FROM device_repair_report WHERE report_no = ?", Long.class, CODE + "RP-" + assetNo);
    }

    private String displayStatus(long deviceId) throws Exception {
        return device(deviceId).path("displayStatus").asText();
    }

    private JsonNode device(long deviceId) throws Exception {
        MvcResult result = getJson("/api/v1/devices/" + deviceId);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private List<String> assetNos(String path) throws Exception {
        return assetNosAs(admin, path);
    }

    /** 用 query 参数传筛选值：中文字面量走 param()，不让 MockMvc 再编码一次。 */
    private List<String> assetNosWith(String... kv) throws Exception {
        MvcResult result = getJsonAs(admin, "/api/v1/devices", kv);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("items").findValuesAsText("assetNo");
    }

    private List<String> assetNosAs(Login who, String path) throws Exception {
        MvcResult result = getJsonAs(who, path);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data").path("items").findValuesAsText("assetNo");
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0 : value.longValue();
    }

    private static String enc(String raw) {
        // URLEncoder 把空格编成 '+'，MockMvc 不按表单语义解 '+"，这里换成 %20
        return java.net.URLEncoder.encode(raw, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
    }

    // ---------- 请求与登录 ----------

    private String code(MvcResult result) throws Exception {
        String body = result.getResponse().getContentAsString();
        assertTrue(result.getResponse().getStatus() >= 400, "期待失败，实际 " + result.getResponse().getStatus() + " " + body);
        return json.readTree(body).path("code").asText();
    }

    private MvcResult perform(MockHttpServletRequestBuilder builder, Login who, String body) throws Exception {
        builder.header("Origin", ORIGIN).header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .cookie(new Cookie(AuthCookies.SESSION, who.token));
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn();
    }

    private MvcResult getJson(String path) throws Exception { return getJsonAs(admin, path); }
    private MvcResult getJsonAs(Login who, String path) throws Exception { return perform(get(path), who, null); }

    private MvcResult getJsonAs(Login who, String path, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return perform(builder, who, null);
    }
    private MvcResult postJson(String path, String body) throws Exception { return postJsonAs(admin, path, body); }
    private MvcResult postJsonAs(Login who, String path, String body) throws Exception { return perform(post(path), who, body); }
    private MvcResult putJson(String path, String body) throws Exception { return perform(put(path), admin, body); }
    private MvcResult deleteJson(String path) throws Exception { return perform(delete(path), admin, null); }
    private MvcResult deleteJsonAs(Login who, String path) throws Exception { return perform(delete(path), who, null); }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S18 账号", null).id());
        if (targetLab == null) {
            jdbc.update("UPDATE sys_user SET role = ? WHERE id = ?", role, id);
        } else {
            jdbc.update("UPDATE sys_user SET role = ?, lab_id = ? WHERE id = ?", role, targetLab, id);
        }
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
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        String csrf = data.path("csrfToken").asText();
        assertNotNull(csrf);
        assertFalse(csrf.isBlank());
        return new Login(200, session.getValue(), csrf);
    }

    private record Login(int status, String token, String csrf) {
    }
}
