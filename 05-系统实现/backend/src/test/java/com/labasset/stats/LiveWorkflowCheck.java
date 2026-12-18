package com.labasset.stats;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 可选的真实浏览器联调，单独执行 -Dtest=LiveWorkflowCheck#browserWorkflow。
 * 复用统计测试夹具，要求独立本地测试库和空闲的 5241 端口。
 */
@AutoConfigureMockMvc
@ActiveProfiles("local")
@EnabledIfSystemProperty(named = "test", matches = ".*LiveWorkflowCheck.*")
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL",
        matches = "jdbc:mysql://127[.]0[.]0[.]1:3306/lab_asset_test[?].*")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=127.0.0.1")
class LiveWorkflowCheck {
    private final HomeAndItemStatsTest fixture = new HomeAndItemStatsTest();
    @Autowired JdbcTemplate jdbc;
    @LocalServerPort int port;

    @BeforeEach
    void prepare(@Autowired AutowireCapableBeanFactory factory) throws Exception {
        assertEquals("lab_asset_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
        factory.autowireBean(fixture);
        cleanup();
        fixture.setUp();
    }

    @AfterEach
    void cleanup() {
        assertEquals("lab_asset_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
        jdbc.update("DELETE r FROM device_return r JOIN asset_borrow b ON b.id = r.borrow_id "
                + "JOIN asset_device d ON d.id = b.asset_device_id WHERE d.asset_no LIKE 'S40C-%'");
        jdbc.update("DELETE b FROM asset_borrow b JOIN asset_device d ON d.id = b.asset_device_id "
                + "WHERE d.asset_no LIKE 'S40C-%'");
        fixture.cleanup();
    }

    private String fixtureUser(String role) {
        return jdbc.queryForObject("SELECT username FROM sys_user WHERE username LIKE 's40check.%' AND role = ?",
                String.class, role);
    }

    @Test
    void browserWorkflow() throws Exception {
        assertEquals("lab_asset_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
        long item = fixture.newConsumable("E2E", "S40 浏览器联调", 6);
        ProcessBuilder run = new ProcessBuilder("python", "-X", "utf8", "tests/live_business.py",
                String.valueOf(port), fixtureUser("ASSET_ADMIN"),
                fixtureUser("USER"), String.valueOf(item));
        run.directory(new java.io.File("../frontend"));
        run.environment().put("FIXTURE_PASSWORD", HomeAndItemStatsTest.PASSWORD);
        run.redirectErrorStream(true);
        Process process = run.start();
        String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        System.out.println(output);
        assertEquals(0, process.waitFor(), output);
        assertEquals(5L, jdbc.queryForObject("SELECT stock FROM consumable WHERE id=?", Long.class, item));
    }
}