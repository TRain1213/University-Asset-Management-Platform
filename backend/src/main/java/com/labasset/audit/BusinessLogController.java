package com.labasset.audit;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponse;
import com.labasset.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 受限业务日志查询（S17 / API-093）：只读、必须给时间窗、只出脱敏投影。 */
@RestController
@RequestMapping("/api/v1/business-logs")
public class BusinessLogController {

    private final BusinessLogService service;

    public BusinessLogController(BusinessLogService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<BusinessLogPageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String startAt,
            @RequestParam(required = false) String endAt,
            @RequestParam(required = false) String labId,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) String resourceId,
            HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        AccessScope scope = AccessScope.of(context.user());
        BusinessLogPageView view = service.list(scope, page, size, q, startAt, endAt, labId, resourceType, resourceId);
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        String requestId = value == null ? "unknown" : value.toString();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(String.valueOf(scope.userId()), requestId, view));
    }
}
