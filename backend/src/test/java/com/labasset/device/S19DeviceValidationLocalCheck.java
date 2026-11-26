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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S19 设备主数据校验核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明四件事：
 * <ul>
 *   <li>必填、长度、格式、数字范围各自被拦，并且提示文案能让人看懂是哪个字段、错在哪；</li>
 *   <li>型号不存在、型号停用、型号所属类别停用，三种「非法类别/型号」都被拒；</li>
 *   <li>只有自动台账、还没有业务历史的新设备可以换型号（连带类别），台账不因此丢；</li>
 *   <li>一旦有真实业务历史（申请明细），型号与派生类别冻结，改名仍然允许。</li>
 * </ul>
 * 临时数据一律 `S19C-` / `s19check.` 前缀，结束按前缀反向清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S19DeviceValidationLocalCheck {

    private static final String PREFIX = "s19check.";
    private static final String CODE = "S19C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S19Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private Login admin;
    private long adminId;
    private long labId;
    private long categoryId;
    private long modelId;

    @BeforeEach
    void setUp() throws Exception {
        String username = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.parseLong(authService.register(username, PASSWORD, "S19 资产管理员", null).id());
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(username, PASSWORD);
        assertEquals(200, admin.status);

        // 自己的类别与型号：用例里会把它们停用，不能拿演示数据开玩笑
        jdbc.update("INSERT INTO sys_device_category (category_code, name, enabled, created_by) VALUES (?, 'S19 测试类别', 1, ?)",
                CODE + "CAT", adminId);
        categoryId = jdbc.queryForObject("SELECT id FROM sys_device_category WHERE category_code = ?", Long.class, CODE + "CAT");
        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S19 测试型号', ?, 'S19 厂商', '规格 A', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE a FROM device_apply a WHERE a.apply_no LIKE ?", CODE + "%");
        jdbc.update("DELETE rr FROM device_repair_report rr JOIN asset_device d ON d.id = rr.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_category WHERE category_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
    }

    @Test
    void requiredFieldsSayWhichFieldAndWhy() throws Exception {
        MvcResult empty = postJson("/api/v1/devices", "{}");
        assertEquals(422, empty.getResponse().getStatus(), body(empty));
        JsonNode payload = json.readTree(body(empty));
        assertEquals("VALIDATION_FAILED", payload.path("code").asText());

        List<String> missing = fieldNames(payload);
        assertTrue(missing.contains("assetNo"), missing.toString());
        assertTrue(missing.contains("name"), missing.toString());
        assertTrue(missing.contains("deviceModelId"), missing.toString());
        assertEquals("REQUIRED", reasonOf(payload, "assetNo"));

        String message = payload.path("data").path("message").asText();
        assertTrue(message.contains("资产编号必填"), message);
        assertTrue(message.contains("名称必填"), message);
        assertTrue(message.contains("设备型号必填"), message);

        // 全是空格也算没填
        MvcResult blank = postJson("/api/v1/devices",
                "{\"assetNo\":\"   \",\"name\":\"   \",\"deviceModelId\":\"   \"}");
        assertEquals(422, blank.getResponse().getStatus(), body(blank));
        assertEquals("REQUIRED", reasonOf(json.readTree(body(blank)), "assetNo"));

        // 编辑同样要求型号：只给名字不能过
        long deviceId = createOk(CODE + "R1", "必填用例设备");
        MvcResult updateMissing = putJson("/api/v1/devices/" + deviceId, "{\"name\":\"只改名\"}");
        assertEquals(422, updateMissing.getResponse().getStatus(), body(updateMissing));
        JsonNode updatePayload = json.readTree(body(updateMissing));
        assertEquals("REQUIRED", reasonOf(updatePayload, "deviceModelId"));
        assertTrue(updatePayload.path("data").path("message").asText().contains("设备型号必填"));
        assertEquals("必填用例设备", device(deviceId).path("name").asText());
    }

    @Test
    void lengthFormatAndNumberRangeRejected() throws Exception {
        String longAssetNo = "S19C-" + "x".repeat(70);
        MvcResult tooLong = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + longAssetNo + "\",\"name\":\"超长编号\",\"deviceModelId\":\"" + modelId + "\"}");
        assertEquals(422, tooLong.getResponse().getStatus(), body(tooLong));
        assertEquals("RANGE", reasonOf(json.readTree(body(tooLong)), "assetNo"));
        assertTrue(json.readTree(body(tooLong)).path("data").path("message").asText().contains("资产编号长度或范围不符"));

        MvcResult longLocation = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "L1\",\"name\":\"库位超长\",\"deviceModelId\":\"" + modelId + "\","
                        + "\"storageLocation\":\"" + "库".repeat(201) + "\"}");
        assertEquals(422, longLocation.getResponse().getStatus(), body(longLocation));
        assertEquals("RANGE", reasonOf(json.readTree(body(longLocation)), "storageLocation"));

        MvcResult notNumber = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "L2\",\"name\":\"型号不是数字\",\"deviceModelId\":\"abc\"}");
        assertEquals(422, notNumber.getResponse().getStatus(), body(notNumber));
        assertEquals("FORMAT", reasonOf(json.readTree(body(notNumber)), "deviceModelId"));

        MvcResult zeroModel = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "L3\",\"name\":\"型号为零\",\"deviceModelId\":\"0\"}");
        assertEquals(422, zeroModel.getResponse().getStatus(), body(zeroModel));
        assertEquals("FORMAT", reasonOf(json.readTree(body(zeroModel)), "deviceModelId"));

        // 19 位但超过 Long.MAX_VALUE：模式合法，是范围问题，由服务端解析时抛
        MvcResult overflow = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "L4\",\"name\":\"型号溢出\",\"deviceModelId\":\"9223372036854775808\"}");
        assertEquals(422, overflow.getResponse().getStatus(), body(overflow));
        assertTrue(json.readTree(body(overflow)).path("data").path("message").asText().contains("超出 BIGINT"));

        MvcResult badTime = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "L5\",\"name\":\"时间不合法\",\"deviceModelId\":\"" + modelId + "\","
                        + "\"acquiredAt\":\"2026-13-40T00:00:00Z\"}");
        assertEquals(422, badTime.getResponse().getStatus(), body(badTime));
        assertTrue(json.readTree(body(badTime)).path("data").path("message").asText().contains("ISO8601"));

        assertEquals(0, count("SELECT COUNT(*) FROM asset_device WHERE asset_no LIKE ?", CODE + "%"));
        assertEquals(0, count("SELECT COUNT(*) FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%"));
    }

    @Test
    void illegalModelAndCategoryRejected() throws Exception {
        // 型号不存在
        MvcResult missingModel = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "M1\",\"name\":\"型号不存在\",\"deviceModelId\":\"" + (modelId + 900000) + "\"}");
        assertEquals(409, missingModel.getResponse().getStatus(), body(missingModel));
        assertEquals("INVALID_REFERENCE", json.readTree(body(missingModel)).path("code").asText());
        assertTrue(json.readTree(body(missingModel)).path("data").path("message").asText().contains("设备型号不存在"));

        // 型号停用
        jdbc.update("UPDATE sys_device_model SET enabled = 0 WHERE id = ?", modelId);
        MvcResult disabledModel = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "M2\",\"name\":\"型号停用\",\"deviceModelId\":\"" + modelId + "\"}");
        assertEquals(422, disabledModel.getResponse().getStatus(), body(disabledModel));
        assertTrue(json.readTree(body(disabledModel)).path("data").path("message").asText().contains("设备型号已停用"));
        jdbc.update("UPDATE sys_device_model SET enabled = 1 WHERE id = ?", modelId);

        // 型号启用、但所属类别停用：派生类别非法，一样不许存
        jdbc.update("UPDATE sys_device_category SET enabled = 0 WHERE id = ?", categoryId);
        MvcResult disabledCategory = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "M3\",\"name\":\"类别停用\",\"deviceModelId\":\"" + modelId + "\"}");
        assertEquals(422, disabledCategory.getResponse().getStatus(), body(disabledCategory));
        assertTrue(json.readTree(body(disabledCategory)).path("data").path("message").asText().contains("所属类别已停用"));
        jdbc.update("UPDATE sys_device_category SET enabled = 1 WHERE id = ?", categoryId);

        // 请求里塞类别（契约里类别由型号派生，不接受入参）
        MvcResult withCategory = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "M4\",\"name\":\"夹带类别\",\"deviceModelId\":\"" + modelId + "\","
                        + "\"deviceCategoryId\":\"" + categoryId + "\"}");
        assertEquals(422, withCategory.getResponse().getStatus(), body(withCategory));
        JsonNode payload = json.readTree(body(withCategory));
        assertEquals("UNKNOWN_FIELD", reasonOf(payload, "deviceCategoryId"));

        assertEquals(0, count("SELECT COUNT(*) FROM asset_device WHERE asset_no LIKE ?", CODE + "%"));
    }

    @Test
    void autoLedgerDoesNotFreezeModelOrCategory() throws Exception {
        long deviceId = createOk(CODE + "F1", "只有台账的设备");
        long ledgerId = jdbc.queryForObject("SELECT id FROM ledger_entry WHERE asset_device_id = ?", Long.class, deviceId);
        assertEquals(0, count("SELECT COUNT(*) FROM device_apply_item WHERE asset_device_id = ?", deviceId),
                "前置：这台设备没有任何申请历史");

        // 同类别的第二个型号：换型号但不换类别
        long siblingModel = insertModel(CODE + "MODEL2", "S19 同类型号", categoryId);
        MvcResult changed = putJson("/api/v1/devices/" + deviceId,
                "{\"name\":\"只有台账的设备\",\"deviceModelId\":\"" + siblingModel + "\"}");
        assertEquals(200, changed.getResponse().getStatus(), body(changed));
        assertEquals("S19 同类型号", json.readTree(body(changed)).path("data").path("modelName").asText());

        // 换到另一个类别下的型号：派生类别跟着变
        long otherCategory = insertCategory(CODE + "CAT2", "S19 另一类别");
        long otherModel = insertModel(CODE + "MODEL3", "S19 异类型号", otherCategory);
        MvcResult changedAgain = putJson("/api/v1/devices/" + deviceId,
                "{\"name\":\"只有台账的设备\",\"deviceModelId\":\"" + otherModel + "\"}");
        assertEquals(200, changedAgain.getResponse().getStatus(), body(changedAgain));
        JsonNode data = json.readTree(body(changedAgain)).path("data");
        assertEquals("S19 异类型号", data.path("modelName").asText());
        assertEquals("S19 另一类别", data.path("categoryName").asText());
        assertEquals(String.valueOf(otherCategory), data.path("deviceCategoryId").asText());

        // 台账没被换掉也没被重建：还是原来那一条
        assertEquals(1, count("SELECT COUNT(*) FROM ledger_entry WHERE asset_device_id = ?", deviceId));
        assertEquals(ledgerId, count("SELECT id FROM ledger_entry WHERE asset_device_id = ?", deviceId));
        assertEquals("设备登记自动建账", jdbc.queryForObject(
                "SELECT remark FROM ledger_entry WHERE id = ?", String.class, ledgerId));
    }

    @Test
    void businessHistoryFreezesModelButKeepsNameEditable() throws Exception {
        long deviceId = createOk(CODE + "F2", "有历史设备");
        long siblingModel = insertModel(CODE + "MODEL4", "S19 历史型号", categoryId);
        insertApplyItem(deviceId, CODE + "F2");

        MvcResult frozen = putJson("/api/v1/devices/" + deviceId,
                "{\"name\":\"有历史设备\",\"deviceModelId\":\"" + siblingModel + "\"}");
        assertEquals(409, frozen.getResponse().getStatus(), body(frozen));
        assertEquals("IMMUTABLE_HISTORY", json.readTree(body(frozen)).path("code").asText());
        assertTrue(json.readTree(body(frozen)).path("data").path("message").asText().contains("不能更换型号"));
        assertEquals(String.valueOf(modelId), device(deviceId).path("deviceModelId").asText());

        // 型号不动、只改名称与位置：允许
        MvcResult renamed = putJson("/api/v1/devices/" + deviceId,
                "{\"name\":\"有历史设备（改名）\",\"deviceModelId\":\"" + modelId + "\",\"storageLocation\":\"A 栋 999\"}");
        assertEquals(200, renamed.getResponse().getStatus(), body(renamed));
        JsonNode data = json.readTree(body(renamed)).path("data");
        assertEquals("有历史设备（改名）", data.path("name").asText());
        assertEquals("A 栋 999", data.path("storageLocation").asText());
        assertEquals(String.valueOf(modelId), data.path("deviceModelId").asText());
    }

    @Test
    void failuresDoNotWriteAnything() throws Exception {
        long devices = count("SELECT COUNT(*) FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        long ledgers = count("SELECT COUNT(*) FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");

        List<MvcResult> attempts = new ArrayList<>();
        attempts.add(postJson("/api/v1/devices", "{}"));
        attempts.add(postJson("/api/v1/devices", "{\"assetNo\":\"" + CODE + "X1\",\"name\":\"缺型号\"}"));
        attempts.add(postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "X2\",\"name\":\"坏型号\",\"deviceModelId\":\"999999999\"}"));
        attempts.add(postJson("/api/v1/devices",
                "{\"assetNo\":\"" + CODE + "X3\",\"name\":\"多字段\",\"deviceModelId\":\"" + modelId + "\",\"labId\":\"1\"}"));
        for (MvcResult result : attempts) {
            assertTrue(result.getResponse().getStatus() >= 400, body(result));
        }

        assertEquals(devices, count("SELECT COUNT(*) FROM asset_device WHERE asset_no LIKE ?", CODE + "%"));
        assertEquals(ledgers, count("SELECT COUNT(*) FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%"));

        // 列表查询的非法枚举也拒绝，不是静默忽略
        MvcResult badStatus = getJsonAs(admin, "/api/v1/devices", "displayStatus", "NOT_A_STATUS");
        assertEquals(422, badStatus.getResponse().getStatus(), body(badStatus));
        assertEquals("VALIDATION_FAILED", json.readTree(body(badStatus)).path("code").asText());
    }

    // ---------- 造数据 ----------

    private long createOk(String assetNo, String name) throws Exception {
        MvcResult result = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + name + "\",\"deviceModelId\":\"" + modelId + "\"}");
        assertEquals(200, result.getResponse().getStatus(), body(result));
        return json.readTree(body(result)).path("data").path("id").asLong();
    }

    private long insertCategory(String code, String name) {
        jdbc.update("INSERT INTO sys_device_category (category_code, name, enabled, created_by) VALUES (?, ?, 1, ?)",
                code, name, adminId);
        return jdbc.queryForObject("SELECT id FROM sys_device_category WHERE category_code = ?", Long.class, code);
    }

    private long insertModel(String code, String name, long targetCategory) {
        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, ?, ?, 'S19 厂商', '规格 B', 1, ?)", code, name, targetCategory, adminId);
        return jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, code);
    }

    private void insertApplyItem(long deviceId, String assetNo) {
        jdbc.update("INSERT INTO device_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, "
                + "purpose, status, submitted_at, expected_return_at) VALUES (?, ?, ?, 'S19 申请人', '演示实验室', "
                + "'校验用', 'APPROVED', UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 7 DAY))",
                CODE + "A-" + assetNo, adminId, labId);
        long applyId = jdbc.queryForObject("SELECT id FROM device_apply WHERE apply_no = ?", Long.class, CODE + "A-" + assetNo);
        jdbc.update("INSERT INTO device_apply_item (device_apply_id, line_no, asset_device_id, asset_no_snapshot, "
                + "device_name_snapshot, model_name_snapshot, category_name_snapshot) "
                + "VALUES (?, 1, ?, ?, '历史设备', 'S19 测试型号', 'S19 测试类别')", applyId, deviceId, assetNo);
    }

    // ---------- 读数与请求 ----------

    private JsonNode device(long deviceId) throws Exception {
        MvcResult result = getJsonAs(admin, "/api/v1/devices/" + deviceId);
        assertEquals(200, result.getResponse().getStatus(), body(result));
        return json.readTree(body(result)).path("data");
    }

    private List<String> fieldNames(JsonNode payload) {
        List<String> names = new ArrayList<>();
        payload.path("data").path("fields").forEach(field -> names.add(field.path("field").asText()));
        return names;
    }

    private String reasonOf(JsonNode payload, String field) {
        for (JsonNode node : payload.path("data").path("fields")) {
            if (field.equals(node.path("field").asText())) {
                return node.path("reason").asText();
            }
        }
        return null;
    }

    private String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0 : value.longValue();
    }

    private MvcResult perform(MockHttpServletRequestBuilder builder, Login who, String payload) throws Exception {
        builder.header("Origin", ORIGIN).header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .cookie(new Cookie(AuthCookies.SESSION, who.token));
        if (payload != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(payload);
        }
        return mvc.perform(builder).andReturn();
    }

    private MvcResult getJsonAs(Login who, String path, String... params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        for (int i = 0; i + 1 < params.length; i += 2) {
            builder.param(params[i], params[i + 1]);
        }
        return perform(builder, who, null);
    }

    private MvcResult postJson(String path, String payload) throws Exception {
        return perform(post(path), admin, payload);
    }

    private MvcResult putJson(String path, String payload) throws Exception {
        return perform(put(path), admin, payload);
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
