package com.labasset.auth;

/** 认证相关的固定名字与请求属性键，集中一处避免写错。 */
public final class AuthCookies {

    public static final String SESSION = "LAB_SESSION";
    public static final String CSRF_HEADER = "X-CSRF-Token";
    public static final String CONTEXT_ATTRIBUTE = "labasset.auth.context";

    private AuthCookies() {
    }
}
