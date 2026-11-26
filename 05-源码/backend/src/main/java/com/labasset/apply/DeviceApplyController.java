package com.labasset.apply;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponses;
import com.labasset.common.Ids;
import com.labasset.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 设备申请接口：API-049 列表、API-050 提交、API-051 详情、API-052 审核、API-053 整单借出。
 *
 * <p>`POST` 需要 `Idempotency-Key` 与 `X-CSRF-Token`，这两项分别在
 * {@code IdempotencyInterceptor} 与 {@code AuthInterceptor} 里统一校验，控制器不重复判。
 */
@RestController
@RequestMapping("/api/v1/device-applications")
public class DeviceApplyController {

    private final DeviceApplyService service;

    public DeviceApplyController(DeviceApplyService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String reviewStatus,
                                  @RequestParam(required = false) String executionStatus,
                                  @RequestParam(required = false) String progress,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        DeviceApplyQuery query = new DeviceApplyQuery(q, labId, reviewStatus, executionStatus, progress);
        DeviceApplyPageView body = service.list(AccessScope.of(context.user()), query, page, size);
        return ApiResponses.ok(0L, body, request);
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody DeviceApplyCreateRequest body,
                                    HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        DeviceApplyView created = service.create(AccessScope.of(context.user()),
                context.user().getDisplayName(), body, requestId(request));
        return ApiResponses.ok(Long.parseLong(created.id()), created, request);
    }

    @PostMapping("/{applyId}/review")
    public ResponseEntity<?> review(@PathVariable String applyId,
                                    @Valid @RequestBody ReviewRequest body,
                                    HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        long id = parseId(applyId);
        DeviceApplyView reviewed = service.review(AccessScope.of(context.user()), id, body, requestId(request));
        return ApiResponses.ok(id, reviewed, request);
    }

    @PostMapping("/{applyId}/lend")
    public ResponseEntity<?> lend(@PathVariable String applyId,
                                  @Valid @RequestBody LendRequest body,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        long id = parseId(applyId);
        DeviceApplyView lent = service.lend(AccessScope.of(context.user()), id, body, requestId(request));
        return ApiResponses.ok(id, lent, request);
    }

    @GetMapping("/{applyId}")
    public ResponseEntity<?> get(@PathVariable String applyId, HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        long id = parseId(applyId);
        DeviceApplyView body = service.get(AccessScope.of(context.user()), id);
        return ApiResponses.ok(id, body, request);
    }

    private static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? null : value.toString();
    }

    private static long parseId(String raw) {
        return Ids.requirePositiveId(raw, "applyId");
    }
}
