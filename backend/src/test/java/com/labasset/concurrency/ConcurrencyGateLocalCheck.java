package com.labasset.concurrency;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AuthCookies;
import com.labasset.auth.AuthService;
import com.labasset.lab.LabService;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 「实验室停用」与「新业务提交 / 申请审核」的真并发交错核对（不叫 *Test，默认不跑）。
 *
 * <p>S15 的 {@code disableWaitsForInFlightBusinessThenBlocksNewOnes} 只证明了两条路都去抢
 * {@code sys_lab} 同一行锁；S29 / S22 的单线程用例只证明了「实验室已停用时被挡住」。
 * 中间那块一直空着：<b>两个事务真交叠时，到底谁先谁后、后来者是不是真的在锁上排队</b>。
 * 本类补的就是这块：一个线程在事务里持锁 + 睡，另一个线程在持锁期间进场，
 * 然后看「完成时刻」与「提交时刻」的相对关系，而不是看谁先被调度到。
 *
 * <p>三个用例，全部落在 {@code RepairReportService.create}、{@code DeviceApplyService.review}
 * 与 {@code LabService.setStatus} 的真实入口上：
 * <ol>
 *   <li>报修先持锁、停用后到 —— 停用必须等到报修提交（COMMIT 释放行锁）之后才返回；</li>
 *   <li>停用先持锁、报修后到 —— 报修排队到停用提交、读到的就是 enabled=0，对使用人员按 404 隐藏，
 *       且一张单都不落、{@code restrict_flag} 保持 0；</li>
 *   <li>停用先持锁、审核后到 —— 审核排队到停用提交后拿 409 STATE_CONFLICT，
 *       申请仍是 PENDING，{@code audit_record} 不新增。</li>
 * </ol>
 *
 * <p>时间断言一律用相对关系（B 结束不早于 A 提交），容差 {@link #TOLERANCE_MS} 只吸收线程调度抖动；
 * 「真插队」会差几百毫秒，几十毫秒的容差糊不过去。临时数据一律 {@code conc.} / {@code CONC-} 前缀。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ConcurrencyGateLocalCheck {

    private static final String PREFIX = "conc.";
    private static final String CODE = "CONC-";
    private static final String ORIGIN = "http://127.0.0.1:5241";
    private static final String PASSWORD = "ConcPassw0rd!1";

    /** 持锁方的持有时间：必须远大于「后到方发一个请求」的耗时，才留得出能观测的排队窗口。 */
    private static final long HOLD_MS = 600;
    /** 后到方等锁方拿到锁之后再进场，模拟「半路插进来的那次提交」。 */
    private static final long LATE_ARRIVAL_MS = 150;
    /** 时间断言容差：只吸收调度与 JVM 抖动，真插队会差几百毫秒。 */
    private static final long TOLERANCE_MS = 50;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AuthService authService;
    @Autowired LabService labService;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager txManager;

    private long labId;
    private long modelId;
    private long deviceId;
    private Login admin;
    private Login sysAdmin;
    private Login user;

    @BeforeEach
    void setUp() throws Exception {
        cleanup();
        long categoryId = jdbc.queryForObject(
                "SELECT id FROM sys_device_category WHERE category_code = 'DEMO-DEV-CAT-01'", Long.class);
        labId = insertLab(CODE + "LAB1", 1);

        String suffix = UUID.randomUUID().toString().substring(0, 4);
        admin = registerAs(PREFIX + "admin" + suffix, "ASSET_ADMIN", labId);
        sysAdmin = registerAs(PREFIX + "sys" + suffix, "SYSTEM_ADMIN", null);
        long adminId = Long.parseLong(admin.userId);

        jdbc.update("INSERT INTO sys_device_model (model_code, name, device_category_id, manufacturer, specification, enabled, created_by) "
                + "VALUES (?, '并发核对型号', ?, '并发核对厂商', '规格 CONC', 1, ?)", CODE + "MODEL1", categoryId, adminId);
        modelId = jdbc.queryForObject("SELECT id FROM sys_device_model WHERE model_code = ?", Long.class, CODE + "MODEL1");

        deviceId = insertDeviceRaw(CODE + "D1", labId, adminId);
        user = registerAs(PREFIX + "u" + suffix, "USER", null);
    }

    @AfterEach
    void cleanup() {
        // 顺序按外键：日志 → 报修记录 → 报修单 → 归还 → 借用 → 审核 → 申请明细 → 申请 → 台账 → 设备 → 型号 → 令牌/会话 → 人 → 实验室
        // （本类不造耗材单据，所以发放/入库/品目这三段没有对应数据，留给耗材相关核对类去清）
        jdbc.update("DELETE bl FROM biz_log bl JOIN sys_user u ON u.id = bl.actor_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM biz_log WHERE object_label_snapshot LIKE ?", CODE + "%");
        jdbc.update("DELETE rr FROM device_repair_record rr JOIN device_repair_report r ON r.id = rr.repair_report_id "
                + "JOIN asset_device d ON d.id = r.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE r FROM device_repair_report r JOIN asset_device d ON d.id = r.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE rt FROM device_return rt JOIN asset_borrow b ON b.id = rt.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE ar FROM audit_record ar JOIN device_apply a ON a.id = ar.device_apply_id "
                + "JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE ar FROM audit_record ar JOIN sys_user u ON u.id = ar.reviewer_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE i FROM device_apply_item i JOIN asset_device d ON d.id = i.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE i FROM device_apply_item i WHERE i.device_apply_id IN (SELECT a.id FROM device_apply a "
                + "JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE a FROM device_apply a JOIN sys_user u ON u.id = a.applicant_id WHERE u.username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE le FROM ledger_entry le JOIN asset_device d ON d.id = le.asset_device_id WHERE d.asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM asset_device WHERE asset_no LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_device_model WHERE model_code LIKE ?", CODE + "%");
        jdbc.update("DELETE FROM sys_request_token WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_session WHERE user_id IN (SELECT id FROM sys_user WHERE username LIKE ?)", PREFIX + "%");
        jdbc.update("DELETE FROM sys_user WHERE username LIKE ?", PREFIX + "%");
        jdbc.update("DELETE FROM sys_lab WHERE lab_code LIKE ?", CODE + "%");
    }

    /**
     * 用例一：报修先持实验室锁，停用后到。
     *
     * <p>A 模拟一次正在提交的报修：开事务 → {@code lockEnabledForNewBusiness} 拿到 sys_lab 行锁 →
     * 停在这个事务里（真实业务在这一段里落报修单、置 restrict_flag、写留痕）→ COMMIT。
     * B 在 A 持锁后进场，走真实端点 {@code PUT /labs/{id}/status} 停用同一实验室。
     * 断言 B <b>完成</b>时刻不早于 A 的 <b>提交</b>时刻：停用只能排在提交之后，不能插进半中间。
     */
    @Test
    void repairHoldsLabLockThenDisableWaitsForCommit() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch lockHeld = new CountDownLatch(1);
        AtomicLong repairCommittedAt = new AtomicLong();
        AtomicLong disableStartedAt = new AtomicLong();
        AtomicLong disableReturnedAt = new AtomicLong();
        AtomicInteger disableStatus = new AtomicInteger(-1);
        try {
            Future<?> inFlightRepair = pool.submit(() -> {
                tx.execute(status -> {
                    labService.lockEnabledForNewBusiness(labId);   // RepairReportService.create 的第一把锁
                    lockHeld.countDown();
                    sleep(HOLD_MS);                                 // 业务还没提交，锁一直握着
                    return null;
                });
                // tx.execute 返回 = COMMIT 已落库、行锁已释放
                repairCommittedAt.set(System.currentTimeMillis());
                return null;
            });

            Future<?> disabling = pool.submit(() -> {
                assertTrue(lockHeld.await(20, TimeUnit.SECONDS), "持锁线程没在 20s 内拿到锁");
                sleep(LATE_ARRIVAL_MS);
                disableStartedAt.set(System.currentTimeMillis());
                disableStatus.set(putJson(sysAdmin, "/api/v1/labs/" + labId + "/status",
                        "{\"status\":\"DISABLED\"}").getResponse().getStatus());
                disableReturnedAt.set(System.currentTimeMillis());
                return null;
            });

            inFlightRepair.get(20, TimeUnit.SECONDS);
            disabling.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        long waitedMs = disableReturnedAt.get() - disableStartedAt.get();
        System.out.println("[CONC] case1 停用请求等待 " + waitedMs + "ms 才完成；"
                + "B 结束比 A 提交晚 " + (disableReturnedAt.get() - repairCommittedAt.get()) + "ms；"
                + "B 进场比 A 提交早 " + (repairCommittedAt.get() - disableStartedAt.get()) + "ms");

        assertEquals(200, disableStatus.get(), "停用最终应成功（只是晚到）");
        assertTrue(disableStartedAt.get() < repairCommittedAt.get(),
                "并发没造出来：停用请求进场时报修事务已经提交，这条用例什么也没证明");
        assertTrue(disableReturnedAt.get() >= repairCommittedAt.get() - TOLERANCE_MS,
                "停用插队了：B 在 A 提交前就完成了（B 结束=" + disableReturnedAt.get()
                        + "，A 提交=" + repairCommittedAt.get() + "，差 "
                        + (disableReturnedAt.get() - repairCommittedAt.get()) + "ms）");
        assertEquals(0, jdbc.queryForObject("SELECT enabled FROM sys_lab WHERE id = ?", Integer.class, labId),
                "停用最终必须落库");

        // 停用生效后，新的报修被挡在同一条锁路径上（404 = 对使用人员隐藏设备）
        long reportsBefore = count("SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = ?", deviceId);
        MvcResult blocked = report(user, deviceId, "停用之后的新报修");
        assertEquals(404, blocked.getResponse().getStatus(), blocked.getResponse().getContentAsString());
        assertEquals(reportsBefore, count("SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = ?", deviceId),
                "被挡住的报修不能落单");
        assertEquals(0, count("SELECT restrict_flag FROM asset_device WHERE id = ?", deviceId),
                "被挡住的报修不能置限制位");
    }

    /**
     * 用例二：停用先持锁，报修后到。
     *
     * <p>A 在事务里 {@code setStatus(DISABLED)}（先 SELECT ... FOR UPDATE 锁住 sys_lab 行，再改 enabled），
     * 然后停在事务里；B 在这期间提交报修，会卡在 {@code lockEnabledForNewBusiness} 的同一行锁上。
     * A 提交后 B 的当前读看到 enabled=0 → 业务侧折成 404「设备不存在」→ 不落单、不置 restrict_flag。
     */
    @Test
    void disableHoldsLabLockThenRepairIsRejected() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch lockHeld = new CountDownLatch(1);
        AtomicLong disableCommittedAt = new AtomicLong();
        AtomicLong repairStartedAt = new AtomicLong();
        AtomicLong repairReturnedAt = new AtomicLong();
        AtomicInteger repairStatus = new AtomicInteger(-1);
        try {
            Future<?> disabling = pool.submit(() -> {
                tx.execute(status -> {
                    labService.setStatus(labId, "DISABLED");   // 锁 sys_lab 行 + 改 enabled，未提交
                    lockHeld.countDown();
                    sleep(HOLD_MS);
                    return null;
                });
                disableCommittedAt.set(System.currentTimeMillis());
                return null;
            });

            Future<?> reporting = pool.submit(() -> {
                assertTrue(lockHeld.await(20, TimeUnit.SECONDS), "持锁线程没在 20s 内拿到锁");
                sleep(LATE_ARRIVAL_MS);
                repairStartedAt.set(System.currentTimeMillis());
                MvcResult res = report(user, deviceId, "停用半路提交报修");
                repairStatus.set(res.getResponse().getStatus());
                repairReturnedAt.set(System.currentTimeMillis());
                return null;
            });

            disabling.get(20, TimeUnit.SECONDS);
            reporting.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        System.out.println("[CONC] case2 报修请求等待 " + (repairReturnedAt.get() - repairStartedAt.get())
                + "ms 才返回；B 结束比 A 提交晚 " + (repairReturnedAt.get() - disableCommittedAt.get()) + "ms；"
                + "B 进场比 A 提交早 " + (disableCommittedAt.get() - repairStartedAt.get()) + "ms");

        assertEquals(404, repairStatus.get(), "停用先提交时，后到的报修必须按设备不存在处理");
        assertTrue(repairStartedAt.get() < disableCommittedAt.get(),
                "并发没造出来：报修进场时停用已经提交，这条用例什么也没证明");
        assertTrue(repairReturnedAt.get() >= disableCommittedAt.get() - TOLERANCE_MS,
                "报修插队了：B 在停用提交前就完成了（B 结束=" + repairReturnedAt.get()
                        + "，A 提交=" + disableCommittedAt.get() + "，差 "
                        + (repairReturnedAt.get() - disableCommittedAt.get()) + "ms）");

        assertEquals(0L, count("SELECT COUNT(*) FROM device_repair_report WHERE asset_device_id = ?", deviceId),
                "被挡住的报修不能落单");
        assertEquals(0, count("SELECT restrict_flag FROM asset_device WHERE id = ?", deviceId),
                "被挡住的报修不能置限制位");
        assertEquals(0, jdbc.queryForObject("SELECT enabled FROM sys_lab WHERE id = ?", Integer.class, labId));
    }

    /**
     * 用例三：停用先持锁，审核后到。
     *
     * <p>与用例二同一条锁路径，换成资产管理员审核一张已提交（PENDING）的申请：
     * B 排队到停用提交后，当前读看到 enabled=0 → {@code lockEnabledForNewBusiness} 抛 STATE_CONFLICT → 409。
     * 审核事实（audit_record）与状态迁移都不能落，申请必须还停在 PENDING。
     */
    @Test
    void disableHoldsLabLockThenReviewIsRejected() throws Exception {
        long applyId = submitApply(user, deviceId);
        assertEquals("PENDING", jdbc.queryForObject(
                "SELECT status FROM device_apply WHERE id = ?", String.class, applyId));
        long auditBefore = count("SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", applyId);
        long logBefore = count("SELECT COUNT(*) FROM biz_log WHERE object_type = 'DEVICE_APPLY' AND object_id = ? "
                + "AND action IN ('DEVICE_APPLY_APPROVED','DEVICE_APPLY_REJECTED')", applyId);

        TransactionTemplate tx = new TransactionTemplate(txManager);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch lockHeld = new CountDownLatch(1);
        AtomicLong disableCommittedAt = new AtomicLong();
        AtomicLong reviewStartedAt = new AtomicLong();
        AtomicLong reviewReturnedAt = new AtomicLong();
        AtomicInteger reviewStatus = new AtomicInteger(-1);
        AtomicLong reviewWaitedMs = new AtomicLong();
        try {
            Future<?> disabling = pool.submit(() -> {
                tx.execute(status -> {
                    labService.setStatus(labId, "DISABLED");
                    lockHeld.countDown();
                    sleep(HOLD_MS);
                    return null;
                });
                disableCommittedAt.set(System.currentTimeMillis());
                return null;
            });

            Future<?> reviewing = pool.submit(() -> {
                assertTrue(lockHeld.await(20, TimeUnit.SECONDS), "持锁线程没在 20s 内拿到锁");
                sleep(LATE_ARRIVAL_MS);
                reviewStartedAt.set(System.currentTimeMillis());
                reviewStatus.set(review(admin, applyId, "APPROVED", "停用半路审核").getResponse().getStatus());
                reviewReturnedAt.set(System.currentTimeMillis());
                reviewWaitedMs.set(reviewReturnedAt.get() - reviewStartedAt.get());
                return null;
            });

            disabling.get(20, TimeUnit.SECONDS);
            reviewing.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        System.out.println("[CONC] case3 审核请求等待 " + reviewWaitedMs.get() + "ms 才返回；"
                + "B 结束比 A 提交晚 " + (reviewReturnedAt.get() - disableCommittedAt.get()) + "ms；"
                + "B 进场比 A 提交早 " + (disableCommittedAt.get() - reviewStartedAt.get()) + "ms");

        assertEquals(409, reviewStatus.get(), "停用先提交时，后到的审核必须 409");
        assertTrue(reviewStartedAt.get() < disableCommittedAt.get(),
                "并发没造出来：审核进场时停用已经提交，这条用例什么也没证明");
        assertTrue(reviewReturnedAt.get() >= disableCommittedAt.get() - TOLERANCE_MS,
                "审核插队了：B 在停用提交前就完成了（B 结束=" + reviewReturnedAt.get()
                        + "，A 提交=" + disableCommittedAt.get() + "，差 "
                        + (reviewReturnedAt.get() - disableCommittedAt.get()) + "ms）");

        assertEquals("PENDING", jdbc.queryForObject(
                "SELECT status FROM device_apply WHERE id = ?", String.class, applyId),
                "被挡住的审核不能留下结论");
        assertEquals(auditBefore, count("SELECT COUNT(*) FROM audit_record WHERE device_apply_id = ?", applyId),
                "被挡住的审核不能新增 audit_record");
        assertEquals(logBefore, count("SELECT COUNT(*) FROM biz_log WHERE object_type = 'DEVICE_APPLY' AND object_id = ? "
                + "AND action IN ('DEVICE_APPLY_APPROVED','DEVICE_APPLY_REJECTED')", applyId),
                "被挡住的审核不能留「已审」痕迹");
    }

    // ---- 造数与请求 ----

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private long count(String sql, Object... args) {
        Number value = jdbc.queryForObject(sql, Number.class, args);
        return value == null ? 0L : value.longValue();
    }

    private long insertLab(String code, int enabled) {
        jdbc.update("INSERT INTO sys_lab (lab_code, name, location, enabled, remark) "
                + "VALUES (?, ?, '并发核对楼', ?, '并发核对临时')", code, "并发核对实验室 " + code, enabled);
        return jdbc.queryForObject("SELECT id FROM sys_lab WHERE lab_code = ?", Long.class, code);
    }

    private long insertDeviceRaw(String assetNo, long targetLab, long createdBy) {
        jdbc.update("INSERT INTO asset_device (asset_no, name, lab_id, device_model_id, restrict_flag, created_by) "
                + "VALUES (?, '并发核对设备', ?, ?, 0, ?)", assetNo, targetLab, modelId, createdBy);
        long id = jdbc.queryForObject("SELECT id FROM asset_device WHERE asset_no = ?", Long.class, assetNo);
        jdbc.update("INSERT INTO ledger_entry (asset_device_id, maintained_by, maintained_at, remark) "
                + "VALUES (?, ?, UTC_TIMESTAMP(6), '并发核对直插')", id, createdBy);
        return id;
    }

    private MvcResult report(Login who, long targetDeviceId, String fault) throws Exception {
        return postJson(who, "/api/v1/repair-reports",
                "{\"deviceId\":\"" + targetDeviceId + "\",\"faultDescription\":\"" + fault + "\"}", null);
    }

    private long submitApply(Login who, long targetDeviceId) throws Exception {
        String body = "{\"deviceIds\":[\"" + targetDeviceId + "\"],\"purpose\":\"并发核对借用\","
                + "\"expectedReturnAt\":\"" + ZonedDateTime.now(ZoneOffset.UTC).plusDays(7).withNano(0) + "\"}";
        MvcResult created = postJson(who, "/api/v1/device-applications", body, null);
        assertEquals(200, created.getResponse().getStatus(), created.getResponse().getContentAsString());
        return json.readTree(created.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    private MvcResult review(Login who, long applyId, String decision, String opinion) throws Exception {
        return postJson(who, "/api/v1/device-applications/" + applyId + "/review",
                "{\"decision\":\"" + decision + "\",\"opinion\":\"" + opinion + "\"}", null);
    }

    private MvcResult postJson(Login who, String path, String body, String key) throws Exception {
        MockHttpServletRequestBuilder builder = post(path)
                .header("Origin", ORIGIN)
                .header("X-CSRF-Token", who.csrf)
                .header("Idempotency-Key", key == null ? UUID.randomUUID().toString() : key)
                .cookie(new Cookie(AuthCookies.SESSION, who.token));
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(builder).andReturn();
    }

    private MvcResult putJson(Login who, String path, String body) throws Exception {
        return mvc.perform(put(path)
                        .header("Origin", ORIGIN)
                        .header("X-CSRF-Token", who.csrf)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .cookie(new Cookie(AuthCookies.SESSION, who.token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
    }

    private Login registerAs(String username, String role, Long targetLab) throws Exception {
        long id = Long.valueOf(authService.register(username, PASSWORD, "并发核对账号", null).id());
        if (targetLab == null) {
            jdbc.update("UPDATE sys_user SET role = ? WHERE id = ?", role, id);
        } else {
            jdbc.update("UPDATE sys_user SET role = ?, lab_id = ? WHERE id = ?", role, targetLab, id);
        }
        Login login = login(username, PASSWORD);
        assertEquals(200, login.status, "账号 " + username + " 应能登录");
        return new Login(login.status, login.token, login.csrf, String.valueOf(id));
    }

    private Login login(String username, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/v1/auth/login")
                        .header("Origin", ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
        Cookie session = result.getResponse().getCookie(AuthCookies.SESSION);
        if (session == null || result.getResponse().getStatus() != 200) {
            return new Login(result.getResponse().getStatus(), null, null, null);
        }
        JsonNode data = json.readTree(result.getResponse().getContentAsString()).path("data");
        return new Login(200, session.getValue(), data.path("csrfToken").asText(), null);
    }

    private record Login(int status, String token, String csrf, String userId) {
    }
}