package com.labasset.device;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponse;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 设备登记与管理接口（S18，页面在 S24）。
 *
 * <p>角色级授权在 api-roles.json：列表与详情对三类角色开放（差别在数据范围，由服务层按 scope 收口），
 * 新增/改/删只给资产管理员。
 */
@RestController
@RequestMapping("/api/v1/devices")
public class DeviceController {

    private final DeviceService deviceService;

    public DeviceController(DeviceService deviceService) {
        this.deviceService = deviceService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<DevicePageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String labId,
            @RequestParam(required = false) String deviceCategoryId,
            @RequestParam(required = false) String deviceModelId,
            @RequestParam(required = false) String storageLocation,
            @RequestParam(required = false) String displayStatus,
            @RequestParam(required = false) Boolean canBorrow,
            HttpServletRequest request) {
        AccessScope scope = scope(request);
        DeviceQuery query = new DeviceQuery(q, labId, deviceCategoryId, deviceModelId, storageLocation, displayStatus, canBorrow);
        return ApiResponses.ok(scope.userId(), deviceService.list(scope, query, page, size), request);
    }

    @GetMapping("/{deviceId}")
    public ResponseEntity<ApiResponse<DeviceView>> get(@PathVariable long deviceId, HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), deviceService.get(scope, deviceId), request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<DeviceView>> create(@Valid @RequestBody DeviceCreateRequest body,
                                                          HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), deviceService.create(scope, body), request);
    }

    @PutMapping(value = "/{deviceId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<DeviceView>> update(@PathVariable long deviceId,
                                                          @Valid @RequestBody DeviceUpdateRequest body,
                                                          HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), deviceService.update(scope, deviceId, body), request);
    }

    @DeleteMapping("/{deviceId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(@PathVariable long deviceId,
                                                                    HttpServletRequest request) {
        AccessScope scope = scope(request);
        deviceService.delete(scope, deviceId);
        return ApiResponses.ok(scope.userId(), Map.of("deleted", true, "deviceId", String.valueOf(deviceId)), request);
    }

    private AccessScope scope(HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        return AccessScope.of(context.user());
    }
}
