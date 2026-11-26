package com.labasset.bootstrap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

/**
 * S08 本机核对（故意不叫 *Test，默认 mvn test 不会跑）。
 * 只读校验：种子行是否齐全、管理员角色约束、密码哈希能否与初始密码匹配、错误口令是否被拒。
 * 不打印明文口令，也不打印完整哈希。
 * 运行方式：先在同一会话里设置 LABASSET_INIT_ADMIN_PASSWORD 并执行过初始化，再
 *   mvn -B test -Dtest=S08InitLocalCheck
 */
@SpringBootTest
@ActiveProfiles("local")
class S08InitLocalCheck {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void 初始化结果可核对() {
        char[] password = System.getenv("LABASSET_INIT_ADMIN_PASSWORD") == null
                ? new char[0]
                : System.getenv("LABASSET_INIT_ADMIN_PASSWORD").toCharArray();
        assertTrue(password.length > 0, "需要先设置 LABASSET_INIT_ADMIN_PASSWORD 才能核对哈希");

        Integer tables = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()", Integer.class);
        assertEquals(25, tables, "目标库应有 25 张表");

        String hash = jdbc.queryForObject(
                "SELECT password_hash FROM sys_user WHERE username = ?", String.class, InitService.ADMIN_USERNAME);
        assertNotNull(hash, "应存在初始化生成的管理员");
        assertTrue(hash.startsWith("pbkdf2-sha256$210000$"), "哈希应带算法与迭代参数，实际前缀不符");
        assertTrue(PasswordHasher.matches(password, hash), "初始密码应与库内哈希匹配");
        assertFalse(PasswordHasher.matches("not-the-initial-password".toCharArray(), hash), "错误口令必须不匹配");

        String role = jdbc.queryForObject(
                "SELECT role FROM sys_user WHERE username = ?", String.class, InitService.ADMIN_USERNAME);
        assertEquals("SYSTEM_ADMIN", role);
        Long labId = jdbc.queryForObject(
                "SELECT lab_id FROM sys_user WHERE username = ?", Long.class, InitService.ADMIN_USERNAME);
        assertNull(labId, "SYSTEM_ADMIN 的 lab_id 必须为空");

        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_lab WHERE lab_code = ?", Integer.class, InitService.DEMO_LAB_CODE));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_device_category WHERE category_code = ?", Integer.class,
                InitService.DEMO_DEVICE_CATEGORY_CODE));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sys_consumable_category WHERE category_code = ?", Integer.class,
                InitService.DEMO_CONSUMABLE_CATEGORY_CODE));

        Long adminId = jdbc.queryForObject(
                "SELECT id FROM sys_user WHERE username = ?", Long.class, InitService.ADMIN_USERNAME);
        assertEquals(adminId, jdbc.queryForObject(
                "SELECT created_by FROM sys_device_category WHERE category_code = ?", Long.class,
                InitService.DEMO_DEVICE_CATEGORY_CODE), "分类的创建人应指向初始化生成的管理员");

        System.out.println("S08 核对通过：25 表 / 4 条种子数据 / 哈希与初始密码匹配 / 错误口令被拒");
    }
}