package com.labasset.inbound;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponse;
import com.labasset.common.ApiResponses;
import com.labasset.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 入库单接口（S33，API-073—075）：列表、登记单头单明细、详情。页面在 P20。
 *
 * <p>角色级授权在 {@code api-roles.json}：读写都只给 ASSET_ADMIN（SYSTEM_ADMIN 只读）；
 * USER 连读都拿 403，因为入库单不是公开目录。
 */
@RestController
@RequestMapping("/api/v1/inbound-orders")
public class InboundOrderController {

    private final InboundService service;

    public InboundOrderController(InboundService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<InboundOrderPageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String labId,
            HttpServletRequest request) {
        AccessScope scope = scope(request);
        InboundOrderPageView body = service.list(scope, new InboundOrderQuery(q, labId), page, size);
        return ApiResponses.ok(scope.userId(), body, request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<InboundOrderView>> create(@Valid @RequestBody InboundCreateRequest body,
                                                                HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), service.create(scope, body, requestId(request)), request);
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<ApiResponse<InboundOrderView>> get(@PathVariable long orderId,
                                                             HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), service.get(scope, orderId), request);
    }

    private static AccessScope scope(HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        return AccessScope.of(context.user());
    }

    private static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? null : value.toString();
    }
}