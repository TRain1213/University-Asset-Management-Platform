package com.labasset.health;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 存活探活：只证明「服务能对依赖发一次最轻的往返」，不做业务查询，也不把结果细节带出服务端。
 * 连接来自外部配置的数据源；连不上返回 false，由控制器按契约转 503。
 */
@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);
    private static final int PROBE_TIMEOUT_SECONDS = 2;

    private final DataSource dataSource;

    public HealthService(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public boolean probe() {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(PROBE_TIMEOUT_SECONDS);
            statement.execute("SELECT 1");
            return true;
        } catch (SQLException | RuntimeException ex) {
            // 只记类型与 SQLState，不记 URL、账号、SQL 文本；异常细节留在服务端。
            String sqlState = ex instanceof SQLException se ? se.getSQLState() : null;
            log.warn("数据库探活失败 type={} sqlState={}", ex.getClass().getSimpleName(), sqlState);
            return false;
        }
    }
}