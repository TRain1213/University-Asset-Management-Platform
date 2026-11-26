package com.labasset.consume;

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
 * 耗材发放接口：API-080 发放（挂在申请单上）、API-081 发放单列表、API-082 发放单详情。
 *
 * <p>发放请求的 `Idempotency-Key` 与 `X-CSRF-Token` 由拦截器统一校验；控制器不重复判。
 */
@RestController
@RequestMapping("/api/v1")
public class IssueOrderController {

    private final IssueOrderService service;

    public IssueOrderController(IssueOrderService service) {
        this.service = service;
    }

    @PostMapping("/consumable-applications/{applyId}/issue")
    public ResponseEntity<?> issue(@PathVariable String applyId,
                                   @Valid @RequestBody(required = false) IssueActionRequest body,
                                   HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        long id = parseId(applyId);
        IssueOrderView issued = service.issue(AccessScope.of(context.user()), applyId, body, requestId(request));
        return ApiResponses.ok(id, issued, request);
    }

    @GetMapping("/issue-orders")
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") String page,
                                  @RequestParam(defaultValue = "20") String size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String consumableId,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        IssueOrderPageView body = service.list(AccessScope.of(context.user()),
                page, size, q, labId, consumableId);
        return ApiResponses.ok(0L, body, request);
    }

    @GetMapping("/issue-orders/{orderId}")
    public ResponseEntity<?> get(@PathVariable String orderId, HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        long id = parseId(orderId);
        IssueOrderView body = service.get(AccessScope.of(context.user()), orderId);
        return ApiResponses.ok(id, body, request);
    }

    private static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? null : value.toString();
    }

    private static long parseId(String raw) {
        return Ids.requirePositive(raw, "ID 必须是正整数", "ID 超出范围");
    }
}