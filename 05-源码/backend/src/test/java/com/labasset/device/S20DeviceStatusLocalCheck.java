package com.labasset.device;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import com.labasset.common.BusinessException;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * S20 设备状态推导核对（不叫 *Test，默认不跑）。
 *
 * <p>要证明三件事：
 * <ul>
 *   <li>「借用四态 × 维修三态」十二种组合的展示态与可借标记，与需求规格的定义逐格一致；</li>
 *   <li>列表 SQL 算出来的结论与 {@link DeviceAvailability} 算出来的结论完全相同（两条路径不漂移）；</li>
 *   <li>事实解除后恢复可借；主数据停用只挡住借用、不改展示态。</li>
 * </ul>
 * 临时数据一律 `S20C-` / `s20check.` 前缀，结束反向清。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S20DeviceStatusLocalCheck {

    private static final String PREFIX = "s20check.";
    private static final String CODE = "S20C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S20Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;
    @Autowired DeviceService deviceService;

    private Login admin;
    private long adminId;
    private long labId;
    private long ownLabId;
    private long categoryId;
    private long modelId;

    @BeforeEach
    void setUp() throws Exception {
        // 先清一遍：万一上一个用例死在清理之前，残留会让本轮的实验室编码撞唯一键
        wipe();
        String username = PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4);
        adminId = Long.parseLong(authService.register(username, PASSWORD, "S20 资产管理员", null).id());
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        jdbc.update("UPDATE sys_user SET role = 'ASSET_ADMIN', lab_id = ? WHERE id = ?", labId, adminId);
        admin = login(username, PASSWORD);
        assertEquals(200, admin.status);

        // 自己的实验室、类别、型号：用例要把它们停用，绝不碰演示数据
        jdbc.update("INSERT INTO sys_lab (lab_code, name, location, enabled, remark) VALUES (?, 'S20 实验室', 'S20 楼', 1, 'S20 临时')",
                CODE + "LAB");
        ownLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB");
        // 把管理员与设备都收在自己的实验室里：停用演示实验室会把别人的数据一起卷进来
        jdbc.update("UPDATE sys_user SET lab_id = ? WHERE id = ?", ownLabId, adminId);
        labId = ownLabId;
        jdbc.update("INSERT INTO sys_device_category (category_code, name, enabled, created_by) VALUES (?, 'S20 类别', 1, ?)",
                CODE + "CAT", adminId);
        categoryId = jdbc.queryForObject("SELECT id FROM sys_device_category WHERE category_code = ?", Long.class, CODE + "CAT");
        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, 'S20 型号', ?, 'S20 厂商', '规格 A', 1, ?)", CODE + "MODEL", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL");
    }

    @AfterEach
    void cleanup() {
        wipe();
    }

    private void wipe() {
        jdbc.update("DELETE r FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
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
        // 实验室最后删：sys_user.lab_id 是 RESTRICT 外键，先删人再删实验室
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void borrowTimesRepairMatrixMatchesRequirement() throws Exception {
        // 借用四态：无 / 有效借用 / 有效借用且有待确认归还 / 借用已结束
        // 维修三态：无 / 未闭合报修 / 只有 restrict_flag（报修流程置的冗余标记）
        Map<String, String> expected = new LinkedHashMap<>();
        expected.put("N-N", "AVAILABLE");
        expected.put("N-R", "REPAIRING");
        expected.put("N-F", "REPAIRING");
        expected.put("A-N", "BORROWED");
        expected.put("A-R", "BORROWED_REPAIRING");
        expected.put("A-F", "BORROWED_REPAIRING");
        expected.put("P-N", "RETURN_PENDING");
        expected.put("P-R", "RETURN_PENDING_REPAIRING");
        expected.put("P-F", "RETURN_PENDING_REPAIRING");
        expected.put("E-N", "AVAILABLE");
        expected.put("E-R", "REPAIRING");
        expected.put("E-F", "REPAIRING");

        Map<String, Long> devices = new LinkedHashMap<>();
        for (String key : expected.keySet()) {
            String assetNo = CODE + key;
            long id = createOk(assetNo, "设备 " + key);
            String borrow = key.substring(0, 1);
            String repair = key.substring(2, 3);

            long applyItemId = insertApplyItem(id, assetNo);
            if ("A".equals(borrow)) {
                insertBorrow(applyItemId, id, false);
            } else if ("P".equals(borrow)) {
                long borrowId = insertBorrow(applyItemId, id, false);
                insertPendingReturn(borrowId);
            } else if ("E".equals(borrow)) {
                long borrowId = insertBorrow(applyItemId, id, false);
                jdbc.update("UPDATE asset_borrow SET ended_at = UTC_TIMESTAMP(6) WHERE id = ?", borrowId);
            }
            if ("R".equals(repair)) {
                insertReport(id, assetNo);
            } else if ("F".equals(repair)) {
                jdbc.update("UPDATE asset_device SET restrict_flag = 1 WHERE id = ?", id);
            }
            devices.put(key, id);
        }

        // 逐格：详情接口（SQL 路径）与 DeviceAvailability（Java 路径）必须给出同一个结论
        Map<String, Set<String>> byStatus = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : devices.entrySet()) {
            String key = entry.getKey();
            long id = entry.getValue();
            String want = expected.get(key);

            JsonNode detail = device(id);
            String status = detail.path("displayStatus").asText();
            boolean canBorrow = detail.path("canBorrow").asBoolean();
            assertEquals(want, status, key + " 的展示态不对");
            assertEquals("AVAILABLE".equals(want), canBorrow, key + " 的可借标记不对");
            assertEquals("N".equals(key.substring(0, 1)) || "E".equals(key.substring(0, 1))
                            ? "NONE" : ("P".equals(key.substring(0, 1)) ? "RETURN_PENDING" : "BORROWED"),
                    detail.path("borrowState").asText(), key + " 的借用态标签不对");
            assertEquals(!"N".equals(key.substring(2, 3)), detail.path("repairRestricted").asBoolean(),
                    key + " 的维修限制标记不对");

            DeviceAvailability java = deviceService.availability(id);
            assertEquals(status, java.displayStatus(), key + " 两条路径的展示态不一致");
            assertEquals(canBorrow, java.canBorrow(), key + " 两条路径的可借标记不一致");
            assertEquals(detail.path("borrowState").asText(), java.borrowState(), key + " 两条路径的借用态不一致");
            assertEquals(detail.path("repairRestricted").asBoolean(), java.repairRestricted(),
                    key + " 两条路径的维修限制不一致");

            byStatus.computeIfAbsent(status, s -> new LinkedHashSet<>()).add(detail.path("assetNo").asText());
        }

        // 筛选与详情同一套判定：每个桶都拿得到自己那批设备，全量并集等于十二台
        Set<String> seen = new LinkedHashSet<>();
        for (String status : new String[]{"AVAILABLE", "REPAIRING", "BORROWED", "BORROWED_REPAIRING",
                "RETURN_PENDING", "RETURN_PENDING_REPAIRING"}) {
            List<String> got = assetNosWith("displayStatus", status);
            Set<String> want = byStatus.getOrDefault(status, new LinkedHashSet<>());
            assertEquals(new LinkedHashSet<>(got), want, status + " 桶的筛选结果与详情不一致");
            seen.addAll(got);
        }
        assertEquals(new LinkedHashSet<>(devices.keySet().stream().map(k -> CODE + k).toList()), seen);

        // 可借筛选：只有 N-N 与 E-N 两台
        List<String> borrowable = assetNosWith("canBorrow", "true");
        assertEquals(new LinkedHashSet<>(List.of(CODE + "N-N", CODE + "E-N")), new LinkedHashSet<>(borrowable));
    }

    @Test
    void closingFactsRestoresAvailability() throws Exception {
        long id = createOk(CODE + "R1", "先占用后恢复");
        long applyItemId = insertApplyItem(id, CODE + "R1");
        long borrowId = insertBorrow(applyItemId, id, false);
        insertPendingReturn(borrowId);
        insertReport(id, CODE + "R1");
        jdbc.update("UPDATE asset_device SET restrict_flag = 1 WHERE id = ?", id);

        assertEquals("RETURN_PENDING_REPAIRING", device(id).path("displayStatus").asText());
        assertFalse(device(id).path("canBorrow").asBoolean());
        assertEquals("STATE_CONFLICT", assertThrows(BusinessException.class,
                () -> deviceService.requireBorrowable(id, "设备")).code().name());

        // 先关报修：仍因借用在手不可借
        jdbc.update("UPDATE device_repair_report SET status = 'COMPLETED', closed_at = UTC_TIMESTAMP(6) "
                + "WHERE asset_device_id = ?", id);
        jdbc.update("UPDATE asset_device SET restrict_flag = 0 WHERE id = ?", id);
        assertEquals("RETURN_PENDING", device(id).path("displayStatus").asText());
        assertFalse(device(id).path("canBorrow").asBoolean());

        // 再结束借用：归还单随借用结束不再算「待确认」，设备回到可借
        jdbc.update("UPDATE asset_borrow SET ended_at = UTC_TIMESTAMP(6) WHERE id = ?", borrowId);
        assertEquals("AVAILABLE", device(id).path("displayStatus").asText());
        assertTrue(device(id).path("canBorrow").asBoolean());
        deviceService.requireBorrowable(id, "设备");
    }

    @Test
    void disabledMasterDataBlocksBorrowingOnly() throws Exception {
        long id = createOk(CODE + "D1", "停用只挡借用");
        assertEquals("AVAILABLE", device(id).path("displayStatus").asText());
        assertTrue(device(id).path("canBorrow").asBoolean());

        try {
            jdbc.update("UPDATE sys_lab SET enabled = 0 WHERE id = ?", ownLabId);
            JsonNode disabledLab = device(id);
            assertEquals("AVAILABLE", disabledLab.path("displayStatus").asText(), "实验室停用不改展示态");
            assertFalse(disabledLab.path("canBorrow").asBoolean());
            BusinessException labError = assertThrows(BusinessException.class,
                    () -> deviceService.requireBorrowable(id, "设备"));
            assertEquals("STATE_CONFLICT", labError.code().name());
            assertEquals("设备当前不可借用", labError.getMessage());
        } finally {
            jdbc.update("UPDATE sys_lab SET enabled = 1 WHERE id = ?", ownLabId);
        }

        try {
            jdbc.update("UPDATE sys_device_model SET enabled = 0 WHERE id = ?", modelId);
            assertEquals("AVAILABLE", device(id).path("displayStatus").asText());
            assertFalse(device(id).path("canBorrow").asBoolean());
        } finally {
            jdbc.update("UPDATE sys_device_model SET enabled = 1 WHERE id = ?", modelId);
        }

        try {
            jdbc.update("UPDATE sys_device_category SET enabled = 0 WHERE id = ?", categoryId);
            assertEquals("AVAILABLE", device(id).path("displayStatus").asText());
            assertFalse(device(id).path("canBorrow").asBoolean());
        } finally {
            jdbc.update("UPDATE sys_device_category SET enabled = 1 WHERE id = ?", categoryId);
        }

        // 都恢复后回到可借
        assertEquals("AVAILABLE", device(id).path("displayStatus").asText());
        assertTrue(device(id).path("canBorrow").asBoolean());
        deviceService.requireBorrowable(id, "设备");
    }

    @Test
    void requireBorrowableDoesNotChangeAnything() throws Exception {
        long id = createOk(CODE + "Q1", "判定不改库");
        long applyItemId = insertApplyItem(id, CODE + "Q1");
        insertBorrow(applyItemId, id, false);
        insertReport(id, CODE + "Q1");

        long devices = count("SELECT COUNT(*) FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        long borrows = count("SELECT COUNT(*) FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        long reports = count("SELECT COUNT(*) FROM device_repair_report rr JOIN asset_device d ON d.id = rr.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        long ledgers = count("SELECT COUNT(*) FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");

        for (int i = 0; i < 3; i++) {
            assertEquals("STATE_CONFLICT", assertThrows(BusinessException.class,
                    () -> deviceService.requireBorrowable(id, "设备")).code().name());
        }

        assertEquals(devices, count("SELECT COUNT(*) FROM asset_device WHERE asset_no LIKE ?", CODE + "%"));
        assertEquals(borrows, count("SELECT COUNT(*) FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%"));
        assertEquals(reports, count("SELECT COUNT(*) FROM device_repair_report rr JOIN asset_device d ON d.id = rr.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%"));
        assertEquals(ledgers, count("SELECT COUNT(*) FROM ledger_entry l JOIN asset_device d ON d.id = l.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%"));
        // 判定也不该顺手把 restrict_flag 改动
        assertEquals(0, count("SELECT restrict_flag FROM asset_device WHERE id = ?", id));
    }

    // ---------- 造数据 ----------

    private long createOk(String assetNo, String name) throws Exception {
        MvcResult result = postJson("/api/v1/devices",
                "{\"assetNo\":\"" + assetNo + "\",\"name\":\"" + name + "\",\"deviceModelId\":\"" + modelId + "\"}");
        assertEquals(200, result.getResponse().getStatus(), body(result));
        return json.readTree(body(result)).path("data").path("id").asLong();
    }

    private long insertApplyItem(long deviceId, String assetNo) {
        jdbc.update("INSERT INTO device_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, lab_name_snapshot, "
                + "purpose, status, submitted_at, expected_return_at) VALUES (?, ?, ?, 'S20 申请人', '演示实验室', "
                + "'状态矩阵用', 'APPROVED', UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 7 DAY))",
                CODE + "A-" + assetNo, adminId, labId);
        long applyId = jdbc.queryForObject("SELECT id FROM device_apply WHERE apply_no = ?", Long.class, CODE + "A-" + assetNo);
        jdbc.update("INSERT INTO device_apply_item (device_apply_id, line_no, asset_device_id, asset_no_snapshot, "
                + "device_name_snapshot, model_name_snapshot, category_name_snapshot) "
                + "VALUES (?, 1, ?, ?, 'S20 设备', 'S20 型号', 'S20 类别')", applyId, deviceId, assetNo);
        return jdbc.queryForObject("SELECT id FROM device_apply_item WHERE device_apply_id = ?", Long.class, applyId);
    }

    private long insertBorrow(long applyItemId, long deviceId, boolean alreadyEnded) {
        jdbc.update("INSERT INTO asset_borrow (device_apply_item_id, asset_device_id, borrower_id, borrowed_by, borrowed_at, due_at) "
                + "VALUES (?, ?, ?, ?, UTC_TIMESTAMP(6), DATE_ADD(UTC_TIMESTAMP(6), INTERVAL 7 DAY))",
                applyItemId, deviceId, adminId, adminId);
        long borrowId = jdbc.queryForObject("SELECT id FROM asset_borrow WHERE asset_device_id = ? ORDER BY id DESC LIMIT 1",
                Long.class, deviceId);
        if (alreadyEnded) {
            jdbc.update("UPDATE asset_borrow SET ended_at = UTC_TIMESTAMP(6) WHERE id = ?", borrowId);
        }
        return borrowId;
    }

    private void insertPendingReturn(long borrowId) {
        jdbc.update("INSERT INTO device_return (borrow_id, returned_by, submitted_at, status, condition_note) "
                + "VALUES (?, ?, UTC_TIMESTAMP(6), 'PENDING', '外观完好')", borrowId, adminId);
    }

    private void insertReport(long deviceId, String assetNo) {
        jdbc.update("INSERT INTO device_repair_report (report_no, asset_device_id, lab_id, reporter_id, device_name_snapshot, "
                + "lab_name_snapshot, fault_description, reported_at, status) "
                + "VALUES (?, ?, ?, ?, 'S20 设备', '演示实验室', '屏幕闪烁', UTC_TIMESTAMP(6), 'REPORTED')",
                CODE + "RP-" + assetNo, deviceId, labId, adminId);
    }

    // ---------- 读数与请求 ----------

    private JsonNode device(long deviceId) throws Exception {
        MvcResult result = getJsonAs(admin, "/api/v1/devices/" + deviceId);
        assertEquals(200, result.getResponse().getStatus(), body(result));
        return json.readTree(body(result)).path("data");
    }

    private List<String> assetNosWith(String... kv) throws Exception {
        MvcResult result = getJsonAs(admin, "/api/v1/devices", kv);
        assertEquals(200, result.getResponse().getStatus(), body(result));
        List<String> all = new ArrayList<>();
        json.readTree(body(result)).path("data").path("items").findValuesAsText("assetNo").stream()
                .filter(value -> value.startsWith(CODE))
                .forEach(all::add);
        return all;
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0 : value.longValue();
    }

    private String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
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
