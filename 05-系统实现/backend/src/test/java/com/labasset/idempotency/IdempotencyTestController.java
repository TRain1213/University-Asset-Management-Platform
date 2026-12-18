package com.labasset.idempotency;

import com.labasset.common.ApiResponse;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import com.labasset.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * S13 专用测试端点，只在测试上下文里注册（@Import），不进生产包。
 * 返回里带执行次数，用来证明「同键同载荷只执行一次」。
 */
@RestController
@RequestMapping("/api/v1/test")
public class IdempotencyTestController {

    public static final AtomicInteger EXECUTIONS = new AtomicInteger();

    @PostMapping("/echo")
    public ApiResponse<Map<String, Object>> echo(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        Object flag = body.get("boom");
        if (Boolean.TRUE.equals(flag)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT, "测试用失败");
        }
        int count = EXECUTIONS.incrementAndGet();
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return ApiResponse.ok("test-" + count, value == null ? "unknown" : value.toString(),
                Map.of("executions", count, "echo", body));
    }

    @PostMapping("/echo/{id}")
    public ApiResponse<Map<String, Object>> echoById(@PathVariable String id,
                                                     @RequestBody Map<String, Object> body,
                                                     HttpServletRequest request) {
        int count = EXECUTIONS.incrementAndGet();
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return ApiResponse.ok("test-" + count, value == null ? "unknown" : value.toString(),
                Map.of("executions", count, "id", id, "echo", body));
    }
}
