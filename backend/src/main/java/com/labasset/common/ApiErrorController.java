package com.labasset.common;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 兜住 DispatcherServlet 之外产生的容器级错误（例如非法 URL、过滤器阶段失败），
 * 保证客户端拿到的仍然是 {id, code, requestId, data} 而不是容器默认的 HTML 或裸错误页。
 */
@RestController
public class ApiErrorController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<ErrorEnvelope> handle(HttpServletRequest request) {
        Object statusAttr = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int status = statusAttr instanceof Integer i ? i : 500;
        ErrorCode code = switch (status) {
            case 400, 405, 415 -> ErrorCode.BAD_REQUEST;
            case 401 -> ErrorCode.UNAUTHENTICATED;
            case 403 -> ErrorCode.FORBIDDEN;
            case 404 -> ErrorCode.NOT_FOUND;
            case 503 -> ErrorCode.SERVICE_UNAVAILABLE;
            default -> ErrorCode.INTERNAL_ERROR;
        };
        String requestId = String.valueOf(request.getAttribute(RequestIdFilter.ATTRIBUTE));
        if (requestId == null || "null".equals(requestId)) {
            requestId = "unknown";
        }
        String message = switch (code) {
            case BAD_REQUEST -> "请求无法处理";
            case UNAUTHENTICATED -> "未认证";
            case FORBIDDEN -> "无权访问";
            case NOT_FOUND -> "资源不存在";
            case SERVICE_UNAVAILABLE -> "服务暂不可用";
            default -> "服务内部错误";
        };
        return ResponseEntity.status(code.httpStatus())
                .cacheControl(CacheControl.noStore())
                .body(ErrorEnvelope.of(code, requestId, ErrorData.of(message)));
    }
}