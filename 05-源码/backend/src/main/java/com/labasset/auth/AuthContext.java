package com.labasset.auth;

import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;

/** 从请求属性里取会话上下文；拦截器没放行时按未认证处理。 */
public final class AuthContext {

    private AuthContext() {
    }

    public static SessionContext require(HttpServletRequest request) {
        Object value = request.getAttribute(AuthCookies.CONTEXT_ATTRIBUTE);
        if (value instanceof SessionContext context) {
            return context;
        }
        throw new BusinessException(ErrorCode.UNAUTHENTICATED, "未登录或会话已失效");
    }
}
