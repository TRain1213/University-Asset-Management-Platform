package com.labasset.auth;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 会话令牌与 CSRF 令牌的生成与摘要工具。
 *
 * 令牌只以摘要形式落库（T01 的 token_hash / csrf_token_hash 都是 BINARY(32)）；
 * CSRF 令牌由服务端用密钥对原始会话令牌做域分离 HMAC 派生，因此 GET me 可以从 Cookie 重算，
 * 不需要额外存明文，也不需要轮换会话。
 */
public final class SessionTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String CSRF_DOMAIN = "labasset-csrf|";
    private static final Base64.Encoder URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private SessionTokens() {
    }

    /** 32 字节随机令牌，base64url 无填充后 43 字符（容器列宽足够，Cookie 值合法字符集）。 */
    public static String newToken() {
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        return URL_ENCODER.encodeToString(raw);
    }

    public static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("摘要计算失败", ex);
        }
    }

    /** 域分离 HMAC：同一把密钥下，CSRF 令牌不能反推会话令牌，也不能被别处复用。 */
    public static String csrfFor(String rawToken, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] out = mac.doFinal((CSRF_DOMAIN + rawToken).getBytes(StandardCharsets.UTF_8));
            return URL_ENCODER.encodeToString(out);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("CSRF 令牌派生失败", ex);
        }
    }

    public static boolean same(byte[] left, byte[] right) {
        return left != null && right != null && MessageDigest.isEqual(left, right);
    }
}
