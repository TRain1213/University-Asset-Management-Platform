package com.labasset.health;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.sql.DataSource;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 探活失败只返回 false，不抛、不把异常细节带出去。 */
class HealthServiceTest {

    @Test
    @DisplayName("数据库取不到连接 → probe() 返回 false")
    void probeFailsWhenConnectionUnavailable() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenThrow(new SQLException("Access denied for user 'lab_asset'", "28000"));

        HealthService service = new HealthService(dataSource);

        assertThat(service.probe()).isFalse();
    }
}