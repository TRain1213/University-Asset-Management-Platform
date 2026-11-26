package com.labasset.user;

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
 * 人员管理（S14）：查询、新增、修改、分配角色、启停、删除、重置口令。
 *
 * 角色级授权由 api-roles.json 的规则控制（除 options 外都只允许 SYSTEM_ADMIN）；
 * 实验室范围由 AccessScope 收窄，避免资产管理员拿别人的 labId 去查。
 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<UserPageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String labId,
            HttpServletRequest request) {
        AccessScope scope = scope(request);
        UserPageView view = userService.list(scope, q, role, status, labId, page, size);
        return ok(scope.userId(), view, request);
    }

    @GetMapping("/options")
    public ResponseEntity<ApiResponse<UserPageView>> options(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String labId,
            HttpServletRequest request) {
        AccessScope scope = scope(request);
        UserPageView view = userService.options(scope, q, labId, page, size);
        return ok(scope.userId(), view, request);
    }

    @GetMapping("/{userId}")
    public ResponseEntity<ApiResponse<UserView>> get(@PathVariable long userId, HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), userService.get(userId), request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<UserView>> create(@Valid @RequestBody UserCreateRequest body,
                                                        HttpServletRequest request) {
        AccessScope scope = scope(request);
        UserView view = userService.create(body, scope, requestId(request));
        return ok(scope.userId(), view, request);
    }

    @PutMapping(value = "/{userId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<UserView>> update(@PathVariable long userId,
                                                        @Valid @RequestBody UserUpdateRequest body,
                                                        HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), userService.update(userId, body), request);
    }

    @PutMapping(value = "/{userId}/assignment", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<UserView>> assign(@PathVariable long userId,
                                                        @Valid @RequestBody UserAssignmentRequest body,
                                                        HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), userService.assign(userId, body, scope, requestId(request)), request);
    }

    @PutMapping(value = "/{userId}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<UserView>> setStatus(@PathVariable long userId,
                                                           @Valid @RequestBody StatusRequest body,
                                                           HttpServletRequest request) {
        AccessScope scope = scope(request);
        return ok(scope.userId(), userService.setStatus(userId, body.status(), scope, requestId(request)), request);
    }

    @PostMapping("/{userId}/reset-password")
    public ResponseEntity<ApiResponse<Map<String, Object>>> resetPassword(@PathVariable long userId,
                                                                         @Valid @RequestBody ResetPasswordRequest body,
                                                                         HttpServletRequest request) {
        AccessScope scope = scope(request);
        userService.resetPassword(userId, body.newPassword());
        return ok(scope.userId(), Map.of("reset", true, "userId", String.valueOf(userId)), request);
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(@PathVariable long userId,
                                                                  HttpServletRequest request) {
        AccessScope scope = scope(request);
        userService.delete(userId, scope, requestId(request));
        return ok(scope.userId(), Map.of("deleted", true, "userId", String.valueOf(userId)), request);
    }

    private AccessScope scope(HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        return AccessScope.of(context.user());
    }

    private String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? "unknown" : value.toString();
    }

    private <T> ResponseEntity<ApiResponse<T>> ok(long resultId, T data, HttpServletRequest request) {
        String requestId = requestId(request);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(String.valueOf(resultId), requestId, data));
    }
}
