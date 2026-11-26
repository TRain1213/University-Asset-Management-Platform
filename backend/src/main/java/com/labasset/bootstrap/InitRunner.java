package com.labasset.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.Console;
import java.util.Arrays;

/**
 * S08 初始化入口：只有显式打开 labasset.init.enabled=true 才会执行，正常启动不影响。
 * 密码来源优先级：环境变量 LABASSET_INIT_ADMIN_PASSWORD → 控制台交互输入；两者都没有就中止，不使用任何默认口令。
 * 日志只记结果条数与算法标签，不记明文、不记哈希。
 */
@Component
@ConditionalOnProperty(prefix = "labasset.init", name = "enabled", havingValue = "true")
public class InitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(InitRunner.class);
    private static final String PASSWORD_ENV = "LABASSET_INIT_ADMIN_PASSWORD";

    private final InitService initService;

    @Value("${labasset.init.exit-after:false}")
    private boolean exitAfter;

    public InitRunner(InitService initService) {
        this.initService = initService;
    }

    @Override
    public void run(ApplicationArguments args) {
        int status = 0;
        char[] password = readPassword();
        if (password.length == 0) {
            log.error("未取得初始密码：请设置环境变量 {} 或在控制台输入；已中止，未写入任何数据", PASSWORD_ENV);
            status = 2;
        } else {
            try {
                InitService.Report report = initService.run(password);
                log.info("初始化完成：目标库 {} 张表，新建 {} 条，已存在 {} 条，管理员 user id={}",
                        report.tables(), report.created(), report.existed(), report.adminId());
                log.info("密码哈希算法：{}；本次未重置任何已存在账号的密码", PasswordHasher.describe());
            } catch (RuntimeException ex) {
                log.error("初始化失败：{}", ex.getMessage());
                status = 1;
            } finally {
                Arrays.fill(password, '\0');
            }
        }
        if (exitAfter) {
            System.exit(status);
        }
    }

    private char[] readPassword() {
        String fromEnv = System.getenv(PASSWORD_ENV);
        if (fromEnv != null && !fromEnv.isBlank()) {
            log.info("初始密码来源：环境变量 {}", PASSWORD_ENV);
            return fromEnv.toCharArray();
        }
        Console console = System.console();
        if (console != null) {
            log.info("初始密码来源：控制台交互输入");
            char[] first = console.readPassword("请输入初始管理员密码（不回显）：");
            char[] second = console.readPassword("请再次输入以确认：");
            if (first == null || second == null || !Arrays.equals(first, second)) {
                return new char[0];
            }
            return first;
        }
        return new char[0];
    }
}