package com.labasset.myrecord;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.labasset.auth.AccessScope;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.Instants;
import com.labasset.common.Times;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * P29「本人历史」（S41）。
 *
 * <p>三件事在这里定：范围、投影、白名单。
 * <ul>
 *   <li>范围：本人身份只从会话来，没有 ownerId 之类入参；真正的裁剪在 {@link MyRecordReadMapper} 的 SQL 里，
 *       先裁再分页，total 也只统计授权集合。</li>
 *   <li>投影：只把 `detail_json` 的 summary 与状态拆出来，原始 JSON 不返回。</li>
 *   <li>白名单：变更前后值只给管理类事件、只给字段白名单、每项截到 255 字；使用人员一律 null。</li>
 * </ul>
 */
@Service
public class MyRecordService {

    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;
    private static final int MAX_KEYWORD = 100;
    private static final int MAX_ACTION = 96;
    private static final int MAX_CHANGES = 16;
    private static final int MAX_VALUE = 255;
    private static final Pattern DOCUMENT_NO = Pattern.compile("^[A-Z]{2,3}-\\d{8}-\\d{4}$");

    private static final Set<String> RECORD_TYPES = Set.of(
            "DEVICE_APPLY", "BORROW", "DEVICE_RETURN", "REPAIR_REPORT", "REPAIR_RECORD",
            "CONSUMABLE_APPLY", "ISSUE_ORDER", "AUDIT", "INBOUND_ORDER", "DEVICE", "CONSUMABLE",
            "LEDGER", "DEVICE_CATEGORY", "CONSUMABLE_CATEGORY", "DEVICE_MODEL", "USER", "LAB");

    /** 变更前后值只对这些动作开放，且只取白名单字段；其余一律 null。 */
    private static final Map<String, List<String>> FIELD_WHITELIST = Map.of(
            "USER_CREATED", List.of("username", "role", "labId", "status"),
            "USER_ASSIGNMENT_CHANGED", List.of("role", "labId"),
            "USER_STATUS_CHANGED", List.of("status"),
            "LEDGER_UPDATED", List.of("keeperId", "remark"),
            "DEVICE_APPLY_APPROVED", List.of("status"),
            "DEVICE_APPLY_REJECTED", List.of("status"),
            "CONSUMABLE_APPLY_APPROVED", List.of("status"),
            "CONSUMABLE_APPLY_REJECTED", List.of("status"));

    private final MyRecordReadMapper readMapper;
    private final ObjectMapper json;

    public MyRecordService(MyRecordReadMapper readMapper, ObjectMapper json) {
        this.readMapper = readMapper;
        this.json = json;
    }

    public MyRecordPageView list(AccessScope scope, MyRecordQuery query) {
        int page = page(query.page());
        int size = size(query.size());
        String recordType = recordType(query.recordType());
        String action = action(query.action());
        String keyword = keyword(query.q());
        LocalDateTime from = null;
        LocalDateTime to = null;
        if (notBlank(query.startAt()) || notBlank(query.endAt())) {
            if (!notBlank(query.startAt()) || !notBlank(query.endAt())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "startAt 与 endAt 必须成对出现");
            }
            from = Instants.parseUtc(query.startAt(), "startAt");
            to = Instants.parseUtc(query.endAt(), "endAt");
            if (!from.isBefore(to)) {
                throw new BusinessException(ErrorCode.VALIDATION_FAILED, "startAt 必须早于 endAt");
            }
        }

        String role = scope.role().name();
        Long scopeLabId = scope.labId();
        if ("ASSET_ADMIN".equals(role) && scopeLabId == null) {
            scopeLabId = -1L;   // 没绑实验室的资产管理员只可能看到无实验室的全局事件
        }

        long total = readMapper.count(role, scope.userId(), scopeLabId, recordType, action, keyword, from, to);
        int offset = (page - 1) * size;
        List<MyRecordRow> rows = total == 0
                ? List.of()
                : readMapper.search(role, scope.userId(), scopeLabId, recordType, action, keyword, from, to, offset, size);

        List<MyRecordView> items = new ArrayList<>(rows.size());
        for (MyRecordRow row : rows) {
            items.add(toView(scope, row));
        }
        return MyRecordPageView.of(items, page, size, total);
    }

    private MyRecordView toView(AccessScope scope, MyRecordRow row) {
        JsonNode detail = parse(row.getDetailJson());
        String summary = text(detail, "summary");
        if (!notBlank(summary)) {
            summary = fallbackSummary(row);
        }
        String label = row.getLabel();
        boolean admin = scope.isAssetAdmin() || scope.isSystemAdmin();
        return new MyRecordView(
                "LOG:" + row.getId(),
                row.getObjectType(),
                String.valueOf(row.getObjectId()),
                documentNo(label),
                label,
                row.getLabId() == null ? null : String.valueOf(row.getLabId()),
                row.getAction(),
                text(detail, "after", "status"),
                new MyRecordView.PersonView(String.valueOf(row.getActorId()), row.getActorName()),
                Times.utc(row.getOccurredAt()),
                summary,
                admin ? changes(row.getAction(), detail) : null,
                row.getDetailPath());
    }

    /** 源单号只在快照确实长得像单号时给，避免把设备名当单号显示。 */
    private String documentNo(String label) {
        return label != null && DOCUMENT_NO.matcher(label).matches() ? label : null;
    }

    private String fallbackSummary(MyRecordRow row) {
        String label = row.getLabel() == null ? "#" + row.getObjectId() : row.getLabel();
        return row.getAction() + " " + label;
    }

    private List<FieldChange> changes(String action, JsonNode detail) {
        List<String> fields = FIELD_WHITELIST.get(action);
        if (fields == null || detail == null) {
            return null;
        }
        JsonNode before = detail.path("before");
        JsonNode after = detail.path("after");
        List<FieldChange> list = new ArrayList<>();
        for (String field : fields) {
            if (list.size() >= MAX_CHANGES) {
                break;
            }
            String from = value(before, field);
            String to = value(after, field);
            if (from == null && to == null) {
                continue;
            }
            list.add(new FieldChange(field, from, to));
        }
        return list.isEmpty() ? null : list;
    }

    private String value(JsonNode node, String field) {
        if (node == null || !node.hasNonNull(field)) {
            return null;
        }
        JsonNode raw = node.get(field);
        String text = raw.isTextual() ? raw.asText() : raw.toString();
        if (text.isBlank()) {
            return null;
        }
        return text.length() <= MAX_VALUE ? text : text.substring(0, MAX_VALUE);
    }

    private String text(JsonNode node, String... path) {
        JsonNode current = node;
        for (String step : path) {
            if (current == null || !current.hasNonNull(step)) {
                return null;
            }
            current = current.get(step);
        }
        if (current == null || current.isNull()) {
            return null;
        }
        String value = current.isTextual() ? current.asText() : current.toString();
        return value.isBlank() ? null : value;
    }

    private JsonNode parse(String raw) {
        if (!notBlank(raw)) {
            return null;
        }
        try {
            return json.readTree(raw);
        } catch (Exception e) {
            return null;   // 历史脏数据不该让整页 500，摘要走兜底
        }
    }

    private int page(String raw) {
        if (!notBlank(raw)) {
            return 1;
        }
        long value = parseLong(raw, "page");
        if (value < 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "page 必须是从 1 开始的整数");
        }
        return (int) Math.min(value, 1_000_000L);
    }

    private int size(String raw) {
        if (!notBlank(raw)) {
            return DEFAULT_SIZE;
        }
        long value = parseLong(raw, "size");
        if (value < 1) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 必须是正整数");
        }
        if (value > MAX_SIZE) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "size 最大 " + MAX_SIZE);
        }
        return (int) value;
    }

    private String recordType(String raw) {
        if (!notBlank(raw)) {
            return null;
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!RECORD_TYPES.contains(value)) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "recordType 不是支持的业务对象类型：" + raw.trim());
        }
        return value;
    }

    private String action(String raw) {
        if (!notBlank(raw)) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > MAX_ACTION) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "action 最长 " + MAX_ACTION + " 个字符");
        }
        return value;
    }

    private String keyword(String raw) {
        if (!notBlank(raw)) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > MAX_KEYWORD) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "q 最长 " + MAX_KEYWORD + " 个字符");
        }
        return value;
    }

    private long parseLong(String raw, String field) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是整数");
        }
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}