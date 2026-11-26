package com.labasset.borrow;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 借用查询接口：API-054 列表、API-055 我的借用、API-056 详情。
 *
 * <p>三个都是只读，`Idempotency-Key` 与 CSRF 不适用；角色与范围由拦截器的规则表 + 服务层各守一道。
 */
@RestController
@RequestMapping("/api/v1")
public class BorrowController {

    private final BorrowService service;

    public BorrowController(BorrowService service) {
        this.service = service;
    }

    @GetMapping("/borrows")
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String deviceId,
                                  @RequestParam(required = false) String state,
                                  HttpServletRequest request) {
        BorrowQuery query = new BorrowQuery(page, size, q, labId, deviceId, state);
        BorrowPageView body = service.list(scope(request), query, page, size);
        return ApiResponses.ok(body.total(), body, request);
    }

    @GetMapping("/me/borrows")
    public ResponseEntity<?> mine(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String deviceId,
                                  @RequestParam(required = false) String state,
                                  HttpServletRequest request) {
        BorrowQuery query = new BorrowQuery(page, size, q, labId, deviceId, state);
        BorrowPageView body = service.mine(scope(request), query, page, size);
        return ApiResponses.ok(body.total(), body, request);
    }

    @GetMapping("/borrows/{borrowId}")
    public ResponseEntity<?> get(@PathVariable String borrowId, HttpServletRequest request) {
        BorrowView body = service.get(scope(request), BorrowService.parseId(borrowId, "借用记录"));
        return ApiResponses.ok(Long.parseLong(body.id()), body, request);
    }

    private static AccessScope scope(HttpServletRequest request) {
        return AccessScope.of(AuthContext.require(request).user());
    }
}
