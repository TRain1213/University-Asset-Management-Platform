package com.labasset.consumable;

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
 * 耗材资料与库存目录接口（S32，API-068—072）。页面在 P18。
 *
 * <p>角色级授权在 {@code api-roles.json}：读三类角色都开放（差别在数据范围），写只给资产管理员；
 * SYSTEM_ADMIN 对写接口会拿到 403，这是设计里明确的只读角色。
 */
@RestController
@RequestMapping("/api/v1/consumables")
public class ConsumableController {

    private final ConsumableService consumableService;

    public ConsumableController(ConsumableService consumableService) {
        this.consumableService = consumableService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<ConsumablePageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String labId,
            @RequestParam(required = false) String consumableId,
            @RequestParam(required = false) String consumableCategoryId,
            @RequestParam(required = false) String warningState,
            @RequestParam(required = false) String status,
            HttpServletRequest request) {
        AccessScope scope = scope(request);
        ConsumableQuery query = new ConsumableQuery(q, labId, consumableId, consumableCategoryId, warningState, status);
        return ApiResponses.ok(scope.userId(), consumableService.list(scope, query, page, size), request);
    }

    @GetMapping("/{consumableId}")
    public ResponseEntity<ApiResponse<ConsumableView>> get(@PathVariable long consumableId,
                                                           HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), consumableService.get(scope, consumableId), request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ConsumableView>> create(@Valid @RequestBody ConsumableCreateRequest body,
                                                              HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), consumableService.create(scope, body), request);
    }

    @PutMapping(value = "/{consumableId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<ConsumableView>> update(@PathVariable long consumableId,
                                                              @Valid @RequestBody ConsumableUpdateRequest body,
                                                              HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ApiResponses.ok(scope.userId(), consumableService.update(scope, consumableId, body), request);
    }

    @DeleteMapping("/{consumableId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(@PathVariable long consumableId,
                                                                   HttpServletRequest request) {
        AccessScope scope = scope(request);
        consumableService.delete(scope, consumableId);
        return ApiResponses.ok(scope.userId(), Map.of("deleted", true, "consumableId", String.valueOf(consumableId)), request);
    }

    private AccessScope scope(HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        return AccessScope.of(context.user());
    }
}