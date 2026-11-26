package com.labasset.health;

import com.labasset.common.ApiResponse;
import com.labasset.common.ErrorCode;
import com.labasset.common.ErrorData;
import com.labasset.common.ErrorEnvelope;
import com.labasset.common.RequestIdFilter;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET /api/v1/health（API-095）。
 * 200：{id:"health", code:"OK", requestId, data:{status:"UP"}}，带 X-Request-Id 与 Cache-Control: no-store。
 * 503：依赖不可用，返回统一错误体，不含任何库信息。
 */
@RestController
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping("/api/v1/health")
    public ResponseEntity<Object> health(@RequestAttribute(RequestIdFilter.ATTRIBUTE) String requestId) {
        if (healthService.probe()) {
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noStore())
                    .body(ApiResponse.ok("health", requestId, Health.up()));
        }
        ErrorCode code = ErrorCode.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(code.httpStatus())
                .cacheControl(CacheControl.noStore())
                .body(ErrorEnvelope.of(code, requestId, ErrorData.of("服务暂不可用")));
    }
}