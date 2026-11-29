package com.labasset;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * S01 后端底座入口。
 * 本步只到「能启动 + 健康接口 + 统一异常 + 外部数据源配置」，不含业务表、登录与前端。
 */
@SpringBootApplication
public class LabAssetApplication {

    public static void main(String[] args) {
        SpringApplication.run(LabAssetApplication.class, args);
    }
}