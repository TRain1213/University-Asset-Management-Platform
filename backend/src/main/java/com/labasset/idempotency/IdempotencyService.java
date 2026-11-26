package com.labasset.idempotency;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * 幂等记录的读写（T02 sys_request_token）。
 *
 * 唯一键 (user_id, action_route, idempotency_key) 是唯一的并发仲裁者：先插入者拿到执行权，
 * 后来者按「指纹是否相同 / 是否已完成 / 是否还在进行」分成回放、冲突、进行中三种结果。
 * 只对成功结果负责：失败时删掉占位行，允许同一个键重试；过期记录按新请求重新占用，不自动重放旧结果。
 *
 * 用 REQUIRES_NEW 单独提交，避免业务事务回滚把幂等占位一起回滚（那会让「已提交的成功结果」失去回放体）。
 */
@Service
public class IdempotencyService {

    /** 占位与结果的保留时长；过期后同键按新请求处理。 */
    public static final int RETENTION_HOURS = 24;
    private static final int KEY_MIN = 8;
    private static final int KEY_MAX = 128;

    private final JdbcTemplate jdbc;

    public IdempotencyService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isKeyWellFormed(String key) {
        return key != null && key.length() >= KEY_MIN && key.length() <= KEY_MAX
                && key.chars().allMatch(ch -> ch >= 0x21 && ch <= 0x7e);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Decision claim(long userId, String actionRoute, String idempotencyKey, String requestHash) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime expiresAt = now.plusHours(RETENTION_HOURS);
        try {
            KeyHolder keys = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO sys_request_token (user_id, action_route, idempotency_key, request_hash, state, expires_at) "
                                + "VALUES (?, ?, ?, UNHEX(?), 'IN_PROGRESS', ?)",
                        Statement.RETURN_GENERATED_KEYS);
                ps.setLong(1, userId);
                ps.setString(2, actionRoute);
                ps.setString(3, idempotencyKey);
                ps.setString(4, requestHash);
                ps.setTimestamp(5, Timestamp.valueOf(expiresAt));
                return ps;
            }, keys);
            Number id = keys.getKey();
            return Decision.proceed(id == null ? -1L : id.longValue());
        } catch (DuplicateKeyException duplicate) {
            return resolveExisting(userId, actionRoute, idempotencyKey, requestHash, now, expiresAt);
        }
    }

    private Decision resolveExisting(long userId, String actionRoute, String idempotencyKey,
                                     String requestHash, LocalDateTime now, LocalDateTime expiresAt) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, state, http_status, response_json, expires_at, HEX(request_hash) AS hash "
                        + "FROM sys_request_token WHERE user_id = ? AND action_route = ? AND idempotency_key = ?",
                userId, actionRoute, idempotencyKey);
        if (rows.isEmpty()) {
            // 极窄窗口内对端回滚了占位行，重试一次插入
            return claim(userId, actionRoute, idempotencyKey, requestHash);
        }
        Map<String, Object> row = rows.get(0);
        long id = ((Number) row.get("id")).longValue();
        String storedHash = String.valueOf(row.get("hash")).toLowerCase();
        String state = String.valueOf(row.get("state"));

        if (!storedHash.equals(requestHash.toLowerCase())) {
            return Decision.conflict("相同 Idempotency-Key 的请求内容与首次不一致");
        }
        // 驱动按 useLegacyDatetimeCode 不同，可能给 Timestamp 也可能直接给 LocalDateTime
        Object rawExpiry = row.get("expires_at");
        LocalDateTime rowExpiry;
        if (rawExpiry instanceof Timestamp ts) {
            rowExpiry = ts.toLocalDateTime();
        } else if (rawExpiry instanceof LocalDateTime ldt) {
            rowExpiry = ldt;
        } else {
            rowExpiry = LocalDateTime.MIN;
        }
        if ("SUCCEEDED".equals(state) && rowExpiry.isAfter(now)) {
            Object status = row.get("http_status");
            Object body = row.get("response_json");
            return Decision.replay(id, status == null ? 200 : ((Number) status).intValue(),
                    body == null ? null : String.valueOf(body));
        }
        if ("IN_PROGRESS".equals(state)) {
            return Decision.inProgress("相同 Idempotency-Key 的请求正在处理中，未自动重放");
        }
        // 已过期：条件更新占位，抢到就重新执行
        int reclaimed = jdbc.update(
                "UPDATE sys_request_token SET state = 'IN_PROGRESS', http_status = NULL, response_json = NULL, "
                        + "resource_type = NULL, resource_id = NULL, completed_at = NULL, request_hash = UNHEX(?), "
                        + "expires_at = ? WHERE id = ? AND expires_at <= UTC_TIMESTAMP(6)",
                requestHash, Timestamp.valueOf(expiresAt), id);
        if (reclaimed == 1) {
            return Decision.proceed(id);
        }
        return Decision.inProgress("相同 Idempotency-Key 的请求正在处理中，未自动重放");
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void succeed(long id, int httpStatus, String responseJson) {
        jdbc.update("UPDATE sys_request_token SET state = 'SUCCEEDED', http_status = ?, "
                        + "response_json = CAST(? AS JSON), completed_at = UTC_TIMESTAMP(6) WHERE id = ?",
                httpStatus, responseJson, id);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(long id) {
        jdbc.update("DELETE FROM sys_request_token WHERE id = ? AND state = 'IN_PROGRESS'", id);
    }

    /** 三种去向：继续执行、回放旧结果、拒绝（冲突或进行中）。 */
    public record Decision(Kind kind, Long rowId, Integer status, String body, String message) {

        public enum Kind { PROCEED, REPLAY, CONFLICT, IN_PROGRESS }

        static Decision proceed(long id) {
            return new Decision(Kind.PROCEED, id, null, null, null);
        }

        static Decision replay(long id, int status, String body) {
            return new Decision(Kind.REPLAY, id, status, body, null);
        }

        static Decision conflict(String message) {
            return new Decision(Kind.CONFLICT, null, null, null, message);
        }

        static Decision inProgress(String message) {
            return new Decision(Kind.IN_PROGRESS, null, null, null, message);
        }
    }
}
