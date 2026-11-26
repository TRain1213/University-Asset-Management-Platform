package com.labasset.consumable;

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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * S32 本机真库核对：耗材资料与阈值维护（API-068—072）。
 *
 * <p>类名故意不以 {@code Test} 结尾，默认 {@code mvn test} 不会碰真库；显式执行：
 * {@code mvn -B test -Dtest=S32ConsumableLocalCheck}。
 *
 * <p>覆盖施工单自检：「空单位和负阈值被拒；申请 7 支未入库仍不能改盒；余额清零也不能改单位」，
 * 外加建档 stock=0、台账唯一、历史冻结规格类别、删除三条守卫、角色与 lab 范围、预警边界（相等不预警）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class S32ConsumableLocalCheck {

    private static final String PREFIX = "s32check.";
    private static final String CODE = "S32C-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "S32Passw0rd!1";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired JdbcTemplate jdbc;

    private long labId;
    private long otherLabId;
    private long categoryId;
    private Login admin;
    private Login otherAdmin;
    private Login user;
    private Login sysadmin;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        labId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = 'DEMO-LAB-01'", Long.class);
        categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = 'DEMO-CON-CAT-01'", Long.class);
        jdbc.update("INSERT INTO sys_lab (lab_code, name, enabled) VALUES (?, 'S32 另一实验室', 1)", CODE + "LAB2");
        otherLabId = jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, CODE + "LAB2");
        admin = registerAs(PREFIX + "admin" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", labId);
        long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, admin.username);
        jdbc.update("INSERT INTO sys_consumable_category (category_code, name, enabled, created_by) "
                + "VALUES (?, 'S32 停用类别', 0, ?)", CODE + "CATOFF", adminId);
        otherAdmin = registerAs(PREFIX + "oa" + UUID.randomUUID().toString().substring(0, 4), "ASSET_ADMIN", otherLabId);
        user = registerAs(PREFIX + "u" + UUID.randomUUID().toString().substring(0, 4), "USER", null);
        sysadmin = registerAs(PREFIX + "sys" + UUID.randomUUID().toString().substring(0, 4), "SYSTEM_ADMIN", null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE sr FROM stock_record sr JOIN consumable c ON c.id = sr.consumable_id WHERE c.item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM stock_in_order_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE o FROM stock_in_order o WHERE o.order_no LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM consumable_apply_item i JOIN consumable c ON c.id = i.consumable_id WHERE c.item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE a FROM consumable_apply a WHERE a.apply_no LIKE ?", CODE + "%");
        jdbc.update("DELETE l FROM ledger_entry l JOIN consumable c ON c.id = l.consumable_id WHERE c.item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM consumable WHERE item_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_consumable_category WHERE category_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM biz_log WHERE actor_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    @Test
    void createReturnsZeroStockAndSingleLedger() throws Exception {
        JsonNode created = createOk(admin, CODE + "C1", "S32 移液枪头", "1000 支/盒", "支", categoryId, 5);
        long id = Long.parseLong(created.path("id").asText());

        assertEquals(0, created.path("stock").asLong(), "新建库存必须是 0，初始数量只能走入库");
        assertEquals(5, created.path("warningThreshold").asLong());
        assertEquals("LOW", created.path("warningState").asText(), "stock=0 < 阈值 5，建档即低库存");
        assertEquals("ENABLED", created.path("status").asText());
        assertEquals(false, created.path("unitLocked").asBoolean(), "刚建档没有业务历史，单位未锁");
        assertEquals(labId, Long.parseLong(created.path("labId").asText()), "lab 由管理员会话推导");
        assertEquals("DEMO-LAB-01", consumableLabCode(id));


        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM ledger_entry WHERE consumable_id = ?", Integer.class, id), "建档必须建且只建一条台账");

        JsonNode fetched = getJson(admin, "/api/v1/consumables/" + id);
        assertEquals(created.path("code").asText(), fetched.path("code").asText());
    }

    @Test
    void blankUnitAndNegativeThresholdRejected() throws Exception {
        assertEquals(422, createRaw(admin, CODE + "B1", "S32 空单位", "通用", "", categoryId, 5).getResponse().getStatus());
        assertEquals(422, createRaw(admin, CODE + "B2", "S32 负阈值", "通用", "支", categoryId, -1).getResponse().getStatus());
        assertEquals(422, createRawNoThreshold(admin, CODE + "B3", "S32 缺阈值", "通用", "支", categoryId).getResponse().getStatus());
        assertEquals(422, createRaw(admin, CODE + "B4", "S32 坏状态", "通用", "支", categoryId, 0, "ARCHIVED").getResponse().getStatus());
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM consumable WHERE item_code LIKE ?", Integer.class, CODE + "B%"), "被拒的请求不能落库");
    }

    @Test
    void duplicateCodeAndCategoryChecks() throws Exception {
        createOk(admin, CODE + "D1", "S32 重复编号", "通用", "支", categoryId, 0);

        MvcResult dup = createRaw(admin, CODE + "D1", "S32 重复编号", "通用", "支", categoryId, 0);
        assertEquals(409, dup.getResponse().getStatus());
        assertEquals("DUPLICATE_IDENTIFIER", json.readTree(dup.getResponse().getContentAsString()).path("code").asText());

        MvcResult unknownCategory = createRaw(admin, CODE + "D2", "S32 坏类别", "通用", "支", 99999999L, 0);
        assertEquals(409, unknownCategory.getResponse().getStatus());
        assertEquals("INVALID_REFERENCE", json.readTree(unknownCategory.getResponse().getContentAsString()).path("code").asText());

        long disabledCategory = jdbc.queryForObject(
                "SELECT id FROM sys_consumable_category WHERE category_code = ?", Long.class, CODE + "CATOFF");
        MvcResult disabled = createRaw(admin, CODE + "D3", "S32 停用类别", "通用", "支", disabledCategory, 0);
        assertEquals(422, disabled.getResponse().getStatus(), "停用类别不能被新增品目引用");
    }

    @Test
    void pendingApplyLocksUnitEvenAtZeroStock() throws Exception {
        JsonNode created = createOk(admin, CODE + "P1", "S32 待审申请锁定", "通用", "支", categoryId, 0);
        long id = Long.parseLong(created.path("id").asText());
        insertPendingApply(id, 7);

        JsonNode after = getJson(admin, "/api/v1/consumables/" + id);
        assertEquals(true, after.path("unitLocked").asBoolean(), "有一条申请明细就该锁单位");

        MvcResult changeUnit = updateRaw(admin, id, "S32 待审申请锁定", "通用", "盒", categoryId, 0);
        assertEquals(409, changeUnit.getResponse().getStatus());
        assertEquals("UNIT_HISTORY_LOCKED", json.readTree(changeUnit.getResponse().getContentAsString()).path("code").asText());
        assertEquals("支", jdbc.queryForObject("SELECT unit FROM consumable WHERE id = ?", String.class, id), "被拒后单位不能变");

        // 名称仍可改：只有单位与规格/类别被历史冻结
        MvcResult rename = updateRaw(admin, id, "S32 待审申请锁定（改名）", "通用", "支", categoryId, 1);
        assertEquals(200, rename.getResponse().getStatus(), rename.getResponse().getContentAsString());
        assertEquals(1, json.readTree(rename.getResponse().getContentAsString()).path("data").path("warningThreshold").asLong());
    }

    @Test
    void stockInLocksUnitForever() throws Exception {
        JsonNode created = createOk(admin, CODE + "I1", "S32 入库锁定", "通用", "支", categoryId, 0);
        long id = Long.parseLong(created.path("id").asText());
        insertStockIn(id, 10);
        jdbc.update("UPDATE consumable SET stock = 10 WHERE id = ?", id);

        MvcResult changeUnit = updateRaw(admin, id, "S32 入库锁定", "通用", "盒", categoryId, 0);
        assertEquals(409, changeUnit.getResponse().getStatus());
        assertEquals("UNIT_HISTORY_LOCKED", json.readTree(changeUnit.getResponse().getContentAsString()).path("code").asText());

        // 全部发完、余额回 0，仍然不许改单位
        jdbc.update("UPDATE consumable SET stock = 0 WHERE id = ?", id);
        MvcResult afterZero = updateRaw(admin, id, "S32 入库锁定", "通用", "盒", categoryId, 0);
        assertEquals(409, afterZero.getResponse().getStatus(), "余额清零也不能改单位");
        assertEquals("UNIT_HISTORY_LOCKED", json.readTree(afterZero.getResponse().getContentAsString()).path("code").asText());
    }

    @Test
    void historyFreezesSpecificationAndCategory() throws Exception {
        JsonNode created = createOk(admin, CODE + "H1", "S32 历史冻结", "通用", "支", categoryId, 0);
        long id = Long.parseLong(created.path("id").asText());
        insertPendingApply(id, 3);

        MvcResult changeSpec = updateRaw(admin, id, "S32 历史冻结", "1000 支/盒", "支", categoryId, 0);
        assertEquals(409, changeSpec.getResponse().getStatus());
        assertEquals("IMMUTABLE_HISTORY", json.readTree(changeSpec.getResponse().getContentAsString()).path("code").asText());

        MvcResult changeCategory = updateRaw(admin, id, "S32 历史冻结", "通用", "支", otherCategoryId(), 0);
        assertEquals(409, changeCategory.getResponse().getStatus(), "换类别同样被历史冻结");

        MvcResult ok = updateRaw(admin, id, "S32 历史冻结（改名）", "通用", "支", categoryId, 2);
        assertEquals(200, ok.getResponse().getStatus(), ok.getResponse().getContentAsString());
        assertEquals("S32 历史冻结（改名）", jdbc.queryForObject(
                "SELECT name FROM consumable WHERE id = ?", String.class, id));
    }

    @Test
    void deleteRequiresZeroStockAndNoHistory() throws Exception {
        JsonNode created = createOk(admin, CODE + "X1", "S32 删除守卫", "通用", "支", categoryId, 0);
        long id = Long.parseLong(created.path("id").asText());

        jdbc.update("UPDATE consumable SET stock = 5 WHERE id = ?", id);
        MvcResult withStock = deleteRaw(admin, id);
        assertEquals(409, withStock.getResponse().getStatus());
        assertEquals("STATE_CONFLICT", json.readTree(withStock.getResponse().getContentAsString()).path("code").asText());

        jdbc.update("UPDATE consumable SET stock = 0 WHERE id = ?", id);
        insertPendingApply(id, 1);
        MvcResult withHistory = deleteRaw(admin, id);
        assertEquals(409, withHistory.getResponse().getStatus());
        assertEquals("REFERENCE_EXISTS", json.readTree(withHistory.getResponse().getContentAsString()).path("code").asText());

        // 无历史的另一品目：删得掉，且连台账一起删
        JsonNode clean = createOk(admin, CODE + "X2", "S32 可删品目", "通用", "支", categoryId, 0);
        long cleanId = Long.parseLong(clean.path("id").asText());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entry WHERE consumable_id = ?", Integer.class, cleanId));
        assertEquals(200, deleteRaw(admin, cleanId).getResponse().getStatus());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM consumable WHERE id = ?", Integer.class, cleanId));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM ledger_entry WHERE consumable_id = ?", Integer.class, cleanId));
    }

    @Test
    void warningBoundaryColoursOnlyBelowThreshold() throws Exception {
        JsonNode created = createOk(admin, CODE + "W1", "S32 边界", "通用", "支", categoryId, 5);
        long id = Long.parseLong(created.path("id").asText());

        jdbc.update("UPDATE consumable SET stock = 4 WHERE id = ?", id);
        assertEquals("LOW", getJson(admin, "/api/v1/consumables/" + id).path("warningState").asText());

        jdbc.update("UPDATE consumable SET stock = 5 WHERE id = ?", id);
        assertEquals("NORMAL", getJson(admin, "/api/v1/consumables/" + id).path("warningState").asText(), "相等不预警");

        jdbc.update("UPDATE consumable SET stock = 0, warning_threshold = 0 WHERE id = ?", id);
        assertEquals("NORMAL", getJson(admin, "/api/v1/consumables/" + id).path("warningState").asText(), "阈值 0 表示不预警");

        jdbc.update("UPDATE consumable SET stock = 3, warning_threshold = 5 WHERE id = ?", id);
        JsonNode lowList = getJson(admin, "/api/v1/consumables?warningState=LOW&q=" + CODE + "W1");
        assertEquals(1, lowList.path("total").asInt());
        JsonNode normalList = getJson(admin, "/api/v1/consumables?warningState=NORMAL&q=" + CODE + "W1");
        assertEquals(0, normalList.path("total").asInt());
    }

    @Test
    void roleScopeAndFilters() throws Exception {
        JsonNode enabled = createOk(admin, CODE + "S1", "S32 启用品目", "通用", "支", categoryId, 1);
        long enabledId = Long.parseLong(enabled.path("id").asText());
        JsonNode disabled = createRawOk(admin, CODE + "S2", "S32 停用品目", "通用", "支", categoryId, 1, "DISABLED");
        long disabledId = Long.parseLong(disabled.path("id").asText());
        JsonNode other = createOk(otherAdmin, CODE + "S3", "S32 别 lab 品目", "通用", "支", categoryId, 1);
        long otherId = Long.parseLong(other.path("id").asText());

        // USER：只看启用实验室的启用品目；status=DISABLED 不扩权
        JsonNode userAll = getJson(user, "/api/v1/consumables?size=100");
        boolean seesEnabled = false;
        for (JsonNode item : userAll.path("items")) {
            assertEquals("ENABLED", item.path("status").asText(), "USER 不应看到停用品目");
            if (item.path("id").asText().equals(String.valueOf(enabledId))) {
                seesEnabled = true;
            }
        }
        assertTrue(seesEnabled, "USER 应看到启用实验室的启用品目");
        JsonNode userDisabledFilter = getJson(user, "/api/v1/consumables?status=DISABLED&q=" + CODE + "S");
        boolean seesDisabled = false;
        for (JsonNode item : userDisabledFilter.path("items")) {
            assertEquals("ENABLED", item.path("status").asText(), "USER 传 status=DISABLED 不能看到停用品目");
            if (item.path("id").asText().equals(String.valueOf(disabledId))) {
                seesDisabled = true;
            }
        }
        assertTrue(!seesDisabled, "停用品目对 USER 始终不可见，status 筛选不扩权");
        assertEquals(404, getRaw(user, "/api/v1/consumables/" + disabledId).getResponse().getStatus(), "停用品目对 USER 不存在");
        assertEquals(200, getRaw(user, "/api/v1/consumables/" + otherId).getResponse().getStatus(), "USER 公开目录覆盖全部启用实验室，别的 lab 品目也能看");

        // 资产管理员：他 lab 的品目按不存在处理
        assertEquals(404, getRaw(admin, "/api/v1/consumables/" + otherId).getResponse().getStatus());
        assertEquals(200, getRaw(admin, "/api/v1/consumables/" + disabledId).getResponse().getStatus(), "管理员能看到停用品目");

        // 系统管理员：读全量，写被角色规则拦
        assertEquals(200, getRaw(sysadmin, "/api/v1/consumables/" + otherId).getResponse().getStatus());
        MvcResult sysCreate = createRaw(sysadmin, CODE + "S4", "S32 系统管理员写", "通用", "支", categoryId, 1);
        assertEquals(403, sysCreate.getResponse().getStatus(), "系统管理员只读");

        // USER 不能新增
        assertEquals(403, createRaw(user, CODE + "S5", "S32 用户写", "通用", "支", categoryId, 1).getResponse().getStatus());

        // 筛选与分页：q 命中编号/名称/规格，类别筛选，size 上限 100，页码超尾空 items
        assertEquals(1, getJson(admin, "/api/v1/consumables?q=" + CODE + "S1").path("total").asInt());
        assertEquals(1, getJson(admin, "/api/v1/consumables?q=" + "S32 停用品目").path("total").asInt());
        assertTrue(getJson(admin, "/api/v1/consumables?q=通用&size=100").path("total").asInt() >= 1, "按规格能查到");
        JsonNode byPage = getJson(admin, "/api/v1/consumables?size=1&page=99");
        assertEquals(0, byPage.path("items").size(), "页码超尾返回空 items");
        assertEquals(1, byPage.path("size").asInt());
    }

    // ---- 辅助

    private String consumableLabCode(long id) {
        return jdbc.queryForObject("SELECT l.lab_code FROM consumable c JOIN sys_lab l ON l.id = c.lab_id WHERE c.id = ?",
                String.class, id);
    }

    private long otherCategoryId() {
        long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, admin.username);
        jdbc.update("INSERT INTO sys_consumable_category (category_code, name, enabled, created_by) "
                + "VALUES (?, 'S32 备用类别', 1, ?)", CODE + "CAT2", adminId);
        return jdbc.queryForObject("SELECT id FROM sys_consumable_category WHERE category_code = ?", Long.class, CODE + "CAT2");
    }

    private JsonNode createOk(Login who, String code, String name, String spec, String unit, long category, long threshold) throws Exception {
        return createRawOk(who, code, name, spec, unit, category, threshold, "ENABLED");
    }

    private JsonNode createRawOk(Login who, String code, String name, String spec, String unit, long category,
                                 long threshold, String status) throws Exception {
        MvcResult result = createRaw(who, code, name, spec, unit, category, threshold, status);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private MvcResult createRaw(Login who, String code, String name, String spec, String unit, long category,
                                long threshold) throws Exception {
        return createRaw(who, code, name, spec, unit, category, threshold, "ENABLED");
    }

    /** 阈值缺省（验证「阈值不能 null」时用），其余字段都合法。 */
    private MvcResult createRawNoThreshold(Login who, String code, String name, String spec, String unit, long category)
            throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + name + "\",\"specification\":\"" + spec + "\","
                + "\"unit\":\"" + unit + "\",\"consumableCategoryId\":\"" + category + "\","
                + "\"status\":\"ENABLED\"}";
        return mvc.perform(post("/api/v1/consumables")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult createRaw(Login who, String code, String name, String spec, String unit, long category,
                                long threshold, String status) throws Exception {
        String body = "{\"code\":\"" + code + "\",\"name\":\"" + name + "\",\"specification\":\"" + spec + "\","
                + "\"unit\":\"" + unit + "\",\"consumableCategoryId\":\"" + category + "\","
                + "\"warningThreshold\":" + threshold + ",\"status\":\"" + status + "\",\"remark\":\"S32 备注\"}";
        return mvc.perform(post("/api/v1/consumables")
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult updateRaw(Login who, long id, String name, String spec, String unit, long category, long threshold)
            throws Exception {
        String body = "{\"name\":\"" + name + "\",\"specification\":\"" + spec + "\",\"unit\":\"" + unit + "\","
                + "\"consumableCategoryId\":\"" + category + "\",\"warningThreshold\":" + threshold + ","
                + "\"status\":\"ENABLED\",\"remark\":\"S32 备注\"}";
        return mvc.perform(put("/api/v1/consumables/" + id)
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private MvcResult deleteRaw(Login who, long id) throws Exception {
        return mvc.perform(delete("/api/v1/consumables/" + id)
                        .header("Origin", ORIGIN)
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andReturn();
    }

    private JsonNode getJson(Login who, String path) throws Exception {
        MvcResult result = getRaw(who, path);
        assertEquals(200, result.getResponse().getStatus(), result.getResponse().getContentAsString());
        return json.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private MvcResult getRaw(Login who, String path) throws Exception {
        return mvc.perform(get(path).cookie(new Cookie(AuthCookies.SESSION, who.token))).andReturn();
    }

    /** 造一条待审申请明细（S34 之前用夹具直插，只为了验「单位锁定」这条规则）。 */
    private void insertPendingApply(long consumableId, int quantity) {
        String applyNo = CODE + "APPLY-" + UUID.randomUUID().toString().substring(0, 8);
        long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ?", Long.class, PREFIX + "admin%");
        jdbc.update("INSERT INTO consumable_apply (apply_no, applicant_id, lab_id, applicant_name_snapshot, "
                        + "lab_name_snapshot, purpose, status, submitted_at) VALUES (?, ?, ?, 'S32 申请人', '演示实验室', "
                        + "'S32 申请用途', 'PENDING', UTC_TIMESTAMP(6))",
                applyNo, adminId, labId);
        long applyId = jdbc.queryForObject("SELECT id FROM consumable_apply WHERE apply_no = ?", Long.class, applyNo);
        jdbc.update("INSERT INTO consumable_apply_item (consumable_apply_id, consumable_id, applied_quantity, "
                        + "consumable_name_snapshot, specification_snapshot, unit_snapshot, category_name_snapshot) "
                        + "VALUES (?, ?, ?, 'S32 品目', '通用', '支', '演示耗材分类')",
                applyId, consumableId, quantity);
    }

    /** 造一条入库明细（同 S33 之前的夹具），用来验「入库后单位永久锁定」。 */
    private void insertStockIn(long consumableId, int quantity) {
        String orderNo = CODE + "IN-" + UUID.randomUUID().toString().substring(0, 8);
        long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username LIKE ?", Long.class, PREFIX + "admin%");
        jdbc.update("INSERT INTO stock_in_order (order_no, lab_id, lab_name_snapshot, posted_by, posted_at) "
                + "VALUES (?, ?, '演示实验室', ?, UTC_TIMESTAMP(6))", orderNo, labId, adminId);
        long orderId = jdbc.queryForObject("SELECT id FROM stock_in_order WHERE order_no = ?", Long.class, orderNo);
        jdbc.update("INSERT INTO stock_in_order_item (stock_in_order_id, consumable_id, quantity, "
                        + "consumable_name_snapshot, specification_snapshot, unit_snapshot, category_name_snapshot) "
                        + "VALUES (?, ?, ?, 'S32 品目', '通用', '支', '演示耗材分类')",
                orderId, consumableId, quantity);
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "S32 账号", null).id());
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
            return new Login(result.getResponse().getStatus(), null, null, username);
        }
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        String csrf = data.path("csrfToken").asText();
        assertNotNull(csrf);
        assertTrue(!csrf.isBlank());
        return new Login(200, session.getValue(), csrf, username);
    }

    private record Login(int status, String token, String csrf, String username) {
    }
}