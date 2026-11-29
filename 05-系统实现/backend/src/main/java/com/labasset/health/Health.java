package com.labasset.health;

/** 健康响应数据，对应 OpenAPI Health：只允许 status=UP，不带库连接、版本、配置、表名或记录数。 */
public record Health(String status) {

    public static final String UP = "UP";

    public static Health up() {
        return new Health(UP);
    }
}