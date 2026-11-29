package com.labasset.lab;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponse;
import com.labasset.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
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
 * 实验室维护与启停（S15）。
 *
 * 角色级授权在 api-roles.json：列表/详情允许 SYSTEM_ADMIN 与 ASSET_ADMIN（后者只看自己那一个），
 * 写操作只给 SYSTEM_ADMIN；options 对三类角色都开放，供下拉框用。
 */
@RestController
@RequestMapping("/api/v1/labs")
public class LabController {

    private final LabService labService;

    public LabController(LabService labService) {
        this.labService = labService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<LabPageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), labService.list(scope, q, status, page, size), request);
    }

    @GetMapping("/options")
    public ResponseEntity<ApiResponse<LabOptionPageView>> options(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q,
            HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), labService.options(scope, q, page, size), request);
    }

    @GetMapping("/{labId}")
    public ResponseEntity<ApiResponse<LabView>> get(@PathVariable long labId, HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), labService.get(scope, labId), request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<LabView>> create(@Valid @RequestBody LabCreateRequest body,
                                                       HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), labService.create(body), request);
    }

    @PutMapping(value = "/{labId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<LabView>> update(@PathVariable long labId,
                                                       @Valid @RequestBody LabUpdateRequest body,
                                                       HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), labService.update(labId, body), request);
    }

    @PutMapping(value = "/{labId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<LabView>> setStatus(@PathVariable long labId,
                                                          @Valid @RequestBody LabStatusRequest body,
                                                          HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), labService.setStatus(labId, body.status()), request);
    }

    @DeleteMapping("/{labId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(@PathVariable long labId,
                                                                  HttpServletRequest request) {
        AccessScope scope = scope(request);
        labService.delete(labId);
        return ok(scope.userId(), Map.of("deleted", true, "labId", String.valueOf(labId)), request);
    }

    private AccessScope scope(HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        return AccessScope.of(context.user());
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(long resultId, T data, HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        String requestId = value == null ? "unknown" : value.toString();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(String.valueOf(resultId), requestId, data));
    }
}
