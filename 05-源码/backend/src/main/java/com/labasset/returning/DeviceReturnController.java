package com.labasset.returning;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponses;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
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
 * 归还接口：API-057 列表、API-058 登记、API-059 详情。
 *
 * <p>`POST` 的 `Idempotency-Key` 与 `X-CSRF-Token` 由拦截器统一校验，控制器不重复判。
 */
@RestController
@RequestMapping("/api/v1/device-returns")
public class DeviceReturnController {

    private final DeviceReturnService service;

    public DeviceReturnController(DeviceReturnService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String status,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        DeviceReturnQuery query = new DeviceReturnQuery(q, optionalNumeric(labId, "labId"), status, null, null);
        DeviceReturnPageView body = service.list(AccessScope.of(context.user()), query, page, size);
        return ApiResponses.ok(body.total(), body, request);
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody DeviceReturnCreateRequest body,
                                    HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        DeviceReturnView created = service.create(AccessScope.of(context.user()), body, requestId(request));
        return ApiResponses.ok(Long.parseLong(created.id()), created, request);
    }

    @PostMapping("/{returnId}/confirm")
    public ResponseEntity<?> confirm(@PathVariable String returnId,
                                     @Valid @RequestBody(required = false) ConfirmActionRequest body,
                                     HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        ConfirmActionRequest payload = body == null ? new ConfirmActionRequest(null) : body;
        DeviceReturnView confirmed = service.confirm(AccessScope.of(context.user()),
                numeric(returnId, "returnId"), payload, requestId(request));
        return ApiResponses.ok(Long.parseLong(confirmed.id()), confirmed, request);
    }

    @GetMapping("/{returnId}")
    public ResponseEntity<?> get(@PathVariable String returnId, HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        DeviceReturnView body = service.get(AccessScope.of(context.user()), numeric(returnId, "returnId"));
        return ApiResponses.ok(Long.parseLong(body.id()), body, request);
    }

    private static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? null : value.toString();
    }

    private static Long optionalNumeric(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return numeric(raw, field);
    }

    private static long numeric(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 不能为空");
        }
        try {
            long value = Long.parseLong(raw.trim());
            if (value <= 0) {
                throw new NumberFormatException("non-positive");
            }
            return value;
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, field + " 必须是十进制正整数");
        }
    }
}
