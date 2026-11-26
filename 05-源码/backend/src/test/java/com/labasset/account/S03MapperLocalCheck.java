package com.labasset.account;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.labasset.account.entity.Role;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysSession;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysSessionMapper;
import com.labasset.account.mapper.SysUserMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

/**
 * S03 的 Mapper 本机自检：连真实隔离库 lab_asset_dev，整段放在事务里跑完回滚，不在库里留下数据。
 *
 * 故意不叫 *Test，默认 mvn test 不会执行；需要时显式跑：
 *   mvn -B test -Dtest=S03MapperLocalCheck
 * 前提是本机存在 application-local.properties（已被 .gitignore 排除）。
 */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class S03MapperLocalCheck {

    @Autowired
    private SysLabMapper labMapper;

    @Autowired
    private SysUserMapper userMapper;

    @Autowired
    private SysSessionMapper sessionMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static byte[] sha256(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void mapperRoundTripAgainstRealDatabase() {
        // 0. 连接必须固定在 +00:00（建表.sql 注释要求），否则 created_at 默认值会写成 +08:00 本地时间
        assertEquals("+00:00", jdbcTemplate.queryForObject("SELECT @@session.time_zone", String.class));

        // 1. 实验室：插入拿回自增主键，再按编码查回
        SysLab lab = new SysLab();
        lab.setLabCode("IT-L01");
        lab.setName("Mapper 自检实验室");
        lab.setLocation("测试楼 101");
        assertEquals(1, labMapper.insert(lab));
        assertNotNull(lab.getId(), "自增主键应回填");
        SysLab loadedLab = labMapper.selectByCode("IT-L01");
        assertNotNull(loadedLab);
        assertEquals("Mapper 自检实验室", loadedLab.getName());
        assertEquals(1, loadedLab.getEnabled(), "enabled 应由数据库默认值补 1");
        assertEquals(1, labMapper.countByCode("IT-L01"));

        // 2. 账号：枚举角色写入读回、默认值生效
        SysUser user = new SysUser();
        user.setUsername("it.user.01");
        user.setPasswordHash("$2a$10$NOTAREALHASHUSEDONLYINLOCALCHECKxxxxxxxxxxxxxxxxxxxxxxxxxxx");
        user.setDisplayName("自检账号");
        user.setRole(Role.USER);
        assertEquals(1, userMapper.insert(user));
        assertNotNull(user.getId());
        SysUser loadedUser = userMapper.selectByUsername("it.user.01");
        assertNotNull(loadedUser);
        assertEquals(Role.USER, loadedUser.getRole(), "角色枚举按名称写入读出");
        assertEquals(1, loadedUser.getAuthVersion(), "auth_version 默认 1");
        assertEquals(1, loadedUser.getEnabled());
        assertEquals(1, userMapper.countByUsername("it.user.01"));

        // 3. 授权版本递增（账号行）
        assertEquals(1, userMapper.bumpAuthVersion(loadedUser.getId()));
        assertEquals(2L, userMapper.selectById(loadedUser.getId()).getAuthVersion());

        // 4. 会话：摘要写入、按摘要查回、撤销写 revoked_at
        SysSession session = new SysSession();
        session.setUserId(loadedUser.getId());
        session.setAuthVersion(2L);
        session.setTokenHash(sha256("it-session-token"));
        session.setCsrfTokenHash(sha256("it-csrf-token"));
        session.setExpiresAt(LocalDateTime.now(ZoneOffset.UTC).plusHours(1));
        assertEquals(1, sessionMapper.insert(session));
        assertNotNull(session.getId());
        SysSession loadedSession = sessionMapper.selectByTokenHash(sha256("it-session-token"));
        assertNotNull(loadedSession);
        assertEquals(loadedUser.getId(), loadedSession.getUserId());
        assertEquals(32, loadedSession.getTokenHash().length, "token_hash 应为 32 字节");
        assertEquals(1, sessionMapper.revoke(session.getId()));
        assertNotNull(sessionMapper.selectById(session.getId()).getRevokedAt());
        assertEquals(0, sessionMapper.revoke(session.getId()), "已撤销的会话不重复写撤销时间");

        // 5. 唯一约束仍由数据库兜底（Mapper 不做先查再插）
        AssertionErrors.assertDuplicateKey(() -> {
            SysUser dup = new SysUser();
            dup.setUsername("it.user.01");
            dup.setPasswordHash("$2a$10$NOTAREALHASHUSEDONLYINLOCALCHECKxxxxxxxxxxxxxxxxxxxxxxxxxxx");
            dup.setDisplayName("重复登录名");
            dup.setRole(Role.USER);
            userMapper.insert(dup);
        });
    }

    /** 把 assertThrows 收在一处，避免在事务里散落多个 try。 */
    private static final class AssertionErrors {
        private AssertionErrors() {
        }

        static void assertDuplicateKey(org.junit.jupiter.api.function.Executable executable) {
            Throwable thrown = assertThrows(DuplicateKeyException.class, executable);
            assertTrue(thrown.getMessage() != null && thrown.getMessage().contains("uq_user_username"),
                    "异常应指向 uq_user_username，实际：" + thrown.getMessage());
        }
    }
}