package com.labasset.auth;

/** 注册结果：只返回新账号 ID，不返回任何已存在账号的信息。 */
public record RegisteredView(String id, boolean created) {
}
