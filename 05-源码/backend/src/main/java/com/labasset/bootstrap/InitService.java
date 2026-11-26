package com.labasset.bootstrap;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * S08 初始化：首个系统管理员 + 演示实验室 + 演示分类。
 * 幂等规则：已存在的行绝不覆盖（不重置密码、不改已有资料），重复执行只新增缺失的行。
 * 只使用库内已有字段，不插入角色字典、不写台账日志。
 */
@Service
public class InitService {

    /** 初始化要写的固定键值，改这里等于改初始化内容。 */
    static final String ADMIN_USERNAME = "admin";
    static final String ADMIN_DISPLAY_NAME = "系统管理员";
    static final String DEMO_LAB_CODE = "DEMO-LAB-01";
    static final String DEMO_LAB_NAME = "演示实验室";
    static final String DEMO_DEVICE_CATEGORY_CODE = "DEMO-DEV-CAT-01";
    static final String DEMO_DEVICE_CATEGORY_NAME = "演示设备分类";
    static final String DEMO_CONSUMABLE_CATEGORY_CODE = "DEMO-CON-CAT-01";
    static final String DEMO_CONSUMABLE_CATEGORY_NAME = "演示耗材分类";

    private final JdbcTemplate jdbc;

    public InitService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Report(int tables, int created, int existed, long adminId, List<String> createdItems) {
    }

    @Transactional
    public Report run(char[] adminPassword) {
        int tables = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE()", Integer.class);
        if (tables != 25) {
            throw new IllegalStateException("目标库表数应为 25，实际 " + tables + "，已中止初始化");
        }

        Map<String, Integer> created = new LinkedHashMap<>();
        Map<String, Integer> existed = new LinkedHashMap<>();

        boolean userExists = exists("SELECT COUNT(*) FROM sys_user WHERE username = ?", ADMIN_USERNAME);
        if (!userExists) {
            jdbc.update("""
                    INSERT INTO sys_user (username, password_hash, display_name, role, lab_id, enabled, auth_version)
                    VALUES (?, ?, ?, 'SYSTEM_ADMIN', NULL, 1, 1)
                    ON DUPLICATE KEY UPDATE id = id
                    """, ADMIN_USERNAME, PasswordHasher.hash(adminPassword), ADMIN_DISPLAY_NAME);
        }
        count(created, existed, "sys_user", userExists);

        Long adminId = jdbc.queryForObject("SELECT id FROM sys_user WHERE username = ?", Long.class, ADMIN_USERNAME);

        boolean labExists = exists("SELECT COUNT(*) FROM sys_lab WHERE lab_code = ?", DEMO_LAB_CODE);
        if (!labExists) {
            jdbc.update("""
                    INSERT INTO sys_lab (lab_code, name, location, enabled, remark)
                    VALUES (?, ?, NULL, 1, 'S08 初始化生成的演示数据')
                    ON DUPLICATE KEY UPDATE id = id
                    """, DEMO_LAB_CODE, DEMO_LAB_NAME);
        }
        count(created, existed, "sys_lab", labExists);

        boolean devExists = exists("SELECT COUNT(*) FROM sys_device_category WHERE category_code = ?", DEMO_DEVICE_CATEGORY_CODE);
        if (!devExists) {
            jdbc.update("""
                    INSERT INTO sys_device_category (category_code, name, enabled, remark, created_by)
                    VALUES (?, ?, 1, 'S08 初始化生成的演示数据', ?)
                    ON DUPLICATE KEY UPDATE id = id
                    """, DEMO_DEVICE_CATEGORY_CODE, DEMO_DEVICE_CATEGORY_NAME, adminId);
        }
        count(created, existed, "sys_device_category", devExists);

        boolean conExists = exists("SELECT COUNT(*) FROM sys_consumable_category WHERE category_code = ?", DEMO_CONSUMABLE_CATEGORY_CODE);
        if (!conExists) {
            jdbc.update("""
                    INSERT INTO sys_consumable_category (category_code, name, enabled, remark, created_by)
                    VALUES (?, ?, 1, 'S08 初始化生成的演示数据', ?)
                    ON DUPLICATE KEY UPDATE id = id
                    """, DEMO_CONSUMABLE_CATEGORY_CODE, DEMO_CONSUMABLE_CATEGORY_NAME, adminId);
        }
        count(created, existed, "sys_consumable_category", conExists);

        int createdTotal = created.values().stream().mapToInt(Integer::intValue).sum();
        int existedTotal = existed.values().stream().mapToInt(Integer::intValue).sum();
        return new Report(tables, createdTotal, existedTotal, adminId, List.copyOf(created.keySet()));
    }

    private boolean exists(String sql, Object... args) {
        Integer rows = jdbc.queryForObject(sql, Integer.class, args);
        return rows != null && rows > 0;
    }

    /**
     * 先查后插，由唯一键作为最终保证（并发下仍不会写重复行）。
     * 不用 affected rows 判断：Connector/J 默认带 CLIENT_FOUND_ROWS，命中唯一键的空更新也会返回 1。
     */
    private static void count(Map<String, Integer> created, Map<String, Integer> existed, String table, boolean alreadyExists) {
        if (alreadyExists) {
            existed.put(table, 1);
        } else {
            created.put(table, 1);
        }
    }
}