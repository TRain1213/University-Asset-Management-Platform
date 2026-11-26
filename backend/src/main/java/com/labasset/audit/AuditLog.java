package com.labasset.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.account.entity.SysLab;
import com.labasset.account.entity.SysUser;
import com.labasset.account.mapper.SysLabMapper;
import com.labasset.account.mapper.SysUserMapper;
import com.labasset.auth.AccessScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 业务留痕写入（S17）。
 *
 * 三条纪律：
 * 1. 快照写「当时」的名字：操作人姓名、实验室名、对象标签都存副本，之后改名不影响历史（S16 自检要求）。
 * 2. 前后值只进 detail_json，查询接口不输出（API-093 的脱敏投影）。
 * 3. 这里是「补记」，不是事务开关：调用方在自己的业务事务里调它，业务回滚则留痕一起回滚——
 *    不该出现「操作失败但留了一条成功记录」。
 */
@Component
public class AuditLog {

    private static final Logger log = LoggerFactory.getLogger(AuditLog.class);
    private static final int MAX_SUMMARY = 500;
    private static final int MAX_LABEL = 255;

    private final AuditLogMapper mapper;
    private final SysUserMapper userMapper;
    private final SysLabMapper labMapper;
    private final ObjectMapper json;

    public AuditLog(AuditLogMapper mapper, SysUserMapper userMapper, SysLabMapper labMapper, ObjectMapper json) {
        this.mapper = mapper;
        this.userMapper = userMapper;
        this.labMapper = labMapper;
        this.json = json;
    }

    public void record(AccessScope actor,
                       String requestId,
                       String action,
                       String resourceType,
                       Long resourceId,
                       String label,
                       Long labId,
                       String summary,
                       Map<String, Object> before,
                       Map<String, Object> after) {
        BizLogEntry entry = new BizLogEntry();
        entry.setActorId(actor.userId());
        entry.setActorNameSnapshot(actorName(actor.userId()));
        entry.setAction(action);
        entry.setObjectType(resourceType);
        entry.setObjectId(resourceId);
        entry.setObjectLabelSnapshot(cut(label, MAX_LABEL));
        if (labId != null) {
            SysLab lab = labMapper.selectById(labId);
            entry.setLabIdSnapshot(labId);
            entry.setLabNameSnapshot(lab == null ? null : cut(lab.getName(), 128));
        }
        entry.setDetailJson(detail(requestId, summary, before, after));
        entry.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
        mapper.insert(entry);
        log.info("留痕 action={} type={} id={} actor={}", action, resourceType, resourceId, actor.userId());
    }

    private String detail(String requestId, String summary, Map<String, Object> before, Map<String, Object> after) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("summary", cut(summary, MAX_SUMMARY));
        payload.put("requestId", requestId == null ? "unknown" : requestId);
        payload.put("before", before == null ? Map.of() : before);
        payload.put("after", after == null ? Map.of() : after);
        try {
            return json.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            // 快照序列化失败不该挡住业务，但要把这件事留在应用日志里
            log.warn("留痕快照序列化失败，退回最小记录", e);
            return "{\"summary\":\"" + cut(summary, MAX_SUMMARY).replace("\"", "'")
                    + "\",\"requestId\":\"" + (requestId == null ? "unknown" : requestId) + "\"}";
        }
    }

    private String actorName(long userId) {
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            return "#" + userId;
        }
        return cut(user.getDisplayName() == null || user.getDisplayName().isBlank()
                ? user.getUsername() : user.getDisplayName(), 64);
    }

    private String cut(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
