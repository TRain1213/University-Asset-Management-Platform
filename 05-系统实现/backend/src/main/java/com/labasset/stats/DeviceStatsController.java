package com.labasset.stats;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 设备状态分布接口（S39 / API-090）。下钻不在这里，直接复用 `GET /api/v1/devices` 的过滤。
 */
@RestController
@RequestMapping("/api/v1/stats")
public class DeviceStatsController {

    private final DeviceStatsService service;

    public DeviceStatsController(DeviceStatsService service) {
        this.service = service;
    }

    @GetMapping("/devices")
    public ResponseEntity<?> devices(@RequestParam(required = false) String labId,
                                     @RequestParam(required = false) String deviceCategoryId,
                                     HttpServletRequest request) {
        DeviceStatsView body = service.devices(
                AccessScope.of(AuthContext.require(request).user()), labId, deviceCategoryId);
        return ApiResponses.ok(body.total(), body, request);
    }
}