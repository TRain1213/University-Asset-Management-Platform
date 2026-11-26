package com.labasset.myrecord;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponses;
import com.labasset.common.BusinessException;
import com.labasset.common.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * P29 本人历史（API-092）。
 *
 * <p>没有 ownerId 参数：本人范围只由会话决定；客户端硬塞 ownerId 会被 422 挡回，而不是被静默忽略。
 */
@RestController
@RequestMapping("/api/v1/me/records")
public class MyRecordController {

    private final MyRecordService service;

    public MyRecordController(MyRecordService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) String page,
                                  @RequestParam(required = false) String size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String recordType,
                                  @RequestParam(required = false) String action,
                                  @RequestParam(required = false) String startAt,
                                  @RequestParam(required = false) String endAt,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        if (request.getParameterMap().containsKey("ownerId")) {
            throw new BusinessException(ErrorCode.VALIDATION_FAILED, "本人历史不接受 ownerId 参数，范围只由会话决定");
        }
        MyRecordPageView body = service.list(AccessScope.of(context.user()),
                new MyRecordQuery(page, size, q, recordType, action, startAt, endAt));
        return ApiResponses.ok(body.total(), body, request);
    }
}