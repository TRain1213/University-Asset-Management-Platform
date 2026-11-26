package com.labasset.catalog;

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

/** 设备型号（S16）：维护只给 ASSET_ADMIN，SYSTEM_ADMIN 只读，USER 只能看 options。 */
@RestController
@RequestMapping("/api/v1/device-models")
public class DeviceModelController {

    private final ModelService modelService;

    public DeviceModelController(ModelService modelService) {
        this.modelService = modelService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<ModelPageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String deviceCategoryId,
            @RequestParam(required = false) String status,
            HttpServletRequest request) {
        return ApiResponses.ok(actorId(request),
                modelService.list(q, deviceCategoryId, status, page, size), request);
    }

    @GetMapping("/options")
    public ResponseEntity<ApiResponse<ModelOptionPageView>> options(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q,
            HttpServletRequest request) {
        return ApiResponses.ok(actorId(request), modelService.options(q, page, size), request);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ModelView>> get(@PathVariable long id, HttpServletRequest request) {
        return ApiResponses.ok(actorId(request), modelService.get(id), request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ModelView>> create(@Valid @RequestBody ModelCreateRequest body,
                                                         HttpServletRequest request) {
        long actorId = actorId(request);
        return ApiResponses.ok(actorId, modelService.create(body, actorId), request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ModelView>> update(@PathVariable long id,
                                                         @Valid @RequestBody ModelWriteRequest body,
                                                         HttpServletRequest request) {
        return ApiResponses.ok(actorId(request), modelService.update(id, body), request);
    }

    @PutMapping(value = "/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ModelView>> setStatus(@PathVariable long id,
                                                            @Valid @RequestBody CatalogStatusRequest body,
                                                            HttpServletRequest request) {
        return ApiResponses.ok(actorId(request), modelService.setStatus(id, body.status()), request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(@PathVariable long id,
                                                                  HttpServletRequest request) {
        modelService.delete(id);
        return ApiResponses.ok(actorId(request), Map.of("deleted", true, "id", String.valueOf(id)), request);
    }

    private SessionContext actor(HttpServletRequest request) {
        return AuthContext.require(request);
    }

    private long actorId(HttpServletRequest request) {
        return actor(request).user().getId();
    }
}
