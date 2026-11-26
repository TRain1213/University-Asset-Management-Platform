package com.labasset.auth;

import com.labasset.account.entity.SysUser;
import com.labasset.common.ApiResponse;
import com.labasset.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录、退出与当前用户。
 *
 * 会话 Cookie：LAB_SESSION，HttpOnly、SameSite=Lax、Path=/；本机 HTTP 不加 Secure（正式 HTTPS 部署再加）。
 * 三个接口的成功响应都带 Cache-Control: no-store——响应体里有 CSRF 令牌，不进任何缓存。
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionService sessionService;
    private final OriginGuard originGuard;

    public AuthController(AuthService authService, SessionService sessionService, OriginGuard originGuard) {
        this.authService = authService;
        this.sessionService = sessionService;
        this.originGuard = originGuard;
    }

    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<MeView>> login(@Valid @RequestBody LoginRequest body,
                                                     HttpServletRequest request) {
        originGuard.requireSameOrigin(request);
        AuthService.LoginResult result = authService.login(body.username(), body.password());
        ResponseCookie cookie = ResponseCookie.from(AuthCookies.SESSION, result.issued().token())
                .httpOnly(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(SessionService.IDLE_TIMEOUT)
                .build();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(ApiResponse.ok("session-" + result.issued().sessionId(), requestId(request), result.me()));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<LoggedOutView>> logout(HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        sessionService.revoke(context);
        ResponseCookie cleared = ResponseCookie.from(AuthCookies.SESSION, "")
                .httpOnly(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .body(ApiResponse.ok("session-" + context.session().getId(), requestId(request), new LoggedOutView(true)));
    }

    @GetMapping("/me")
    public ResponseEntity<ApiResponse<MeView>> me(HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        MeView view = MeView.of(context.user(), context.csrfToken(), context.session().getExpiresAt());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(String.valueOf(context.user().getId()), requestId(request), view));
    }

    private String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? "unknown" : value.toString();
    }

    /**
     * 公开注册：只建普通使用人员；不自动登录（响应不带 Set-Cookie）。
     * 与登录一样先做同源校验，缺来源直接 403。
     */
    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<RegisteredView>> register(@Valid @RequestBody RegisterRequest body,
                                                               HttpServletRequest request) {
        originGuard.requireSameOrigin(request);
        RegisteredView registered = authService.register(body.username(), body.password(), body.name(), body.contact());
        return ResponseEntity.status(201)
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(registered.id(), requestId(request), registered));
    }

    /**
     * 自助改口令：成功后 auth_version 已递增、本人全部会话被撤销，因此这里也把这个浏览器的 Cookie 清掉，
     * 前端收到 200 后应回登录页重登（旧 Cookie 已不可用）。
     */
    @PostMapping(value = "/password-change", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<java.util.Map<String, Object>>> changePassword(
            @Valid @RequestBody PasswordChangeRequest body,
            HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        int revoked = authService.changePassword(context, body.currentPassword(), body.newPassword());
        ResponseCookie cleared = ResponseCookie.from(AuthCookies.SESSION, "")
                .httpOnly(true)
                .sameSite("Lax")
                .path("/")
                .maxAge(0)
                .build();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, cleared.toString())
                .body(ApiResponse.ok(String.valueOf(context.user().getId()), requestId(request),
                        java.util.Map.of("changed", true, "revokedSessions", revoked)));
    }

    /** 本人资料替换：只改 name / contact，返回更新后的 Me（CSRF 令牌不变）。 */
    @PutMapping("/me")
    public ResponseEntity<ApiResponse<MeView>> updateMe(@Valid @RequestBody ProfileUpdateRequest body,
                                                        HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        SysUser updated = authService.updateProfile(context, body.name(), body.contact());
        MeView view = MeView.of(updated, context.csrfToken(), context.session().getExpiresAt());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(ApiResponse.ok(String.valueOf(updated.getId()), requestId(request), view));
    }
}
