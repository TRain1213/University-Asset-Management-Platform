package com.labasset.consume;

import com.labasset.apply.ReviewRequest;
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
 * 耗材领用接口：API-076 列表、API-077 提交、API-078 详情、API-079 审核。
 *
 * <p>`POST` 需要 `Idempotency-Key` 与 `X-CSRF-Token`，由拦截器统一校验，这里不重复判。
 */
@RestController
@RequestMapping("/api/v1/consumable-applications")
public class ConsumableApplyController {

    private final ConsumableApplyService service;

    public ConsumableApplyController(ConsumableApplyService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") String page,
                                  @RequestParam(defaultValue = "20") String size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String reviewStatus,
                                  @RequestParam(required = false) String executionStatus,
                                  @RequestParam(required = false) String progress,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        ConsumableApplyPageView body = service.list(AccessScope.of(context.user()),
                page, size, q, labId, reviewStatus, executionStatus, progress);
        return ApiResponses.ok(0L, body, request);
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody ConsumableApplyCreateRequest body,
                                    HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        ConsumableApplyView created = service.create(AccessScope.of(context.user()), body, requestId(request));
        return ApiResponses.ok(Long.parseLong(created.id()), created, request);
    }

    @GetMapping("/{applyId}")
    public ResponseEntity<?> get(@PathVariable String applyId, HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        long id = parseId(applyId);
        ConsumableApplyView body = service.get(AccessScope.of(context.user()), applyId);
        return ApiResponses.ok(id, body, request);
    }

    @PostMapping("/{applyId}/review")
    public ResponseEntity<?> review(@PathVariable String applyId,
                                    @Valid @RequestBody ReviewRequest body,
                                    HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        long id = parseId(applyId);
        ConsumableApplyView reviewed = service.review(AccessScope.of(context.user()), applyId, body, requestId(request));
        return ApiResponses.ok(id, reviewed, request);
    }

    private static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? null : value.toString();
    }

    private static long parseId(String raw) {
        return Ids.requirePositiveId(raw, "applyId");
    }
}