package com.labasset.stock;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 库存与流水净变动核对接口（S38 / API-088）：只读，没有修正端点。
 */
@RestController
@RequestMapping("/api/v1/stock-reconciliations")
public class StockReconciliationController {

    private final StockReconciliationService service;

    public StockReconciliationController(StockReconciliationService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") String page,
                                  @RequestParam(defaultValue = "20") String size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String consumableId,
                                  @RequestParam(required = false) String matched,
                                  HttpServletRequest request) {
        long pageNo = StockReconciliationService.parsePositive(page, "page", 1);
        long pageSize = StockReconciliationService.parseSize(size, 20);
        StockReconciliationPageView body = service.list(
                AccessScope.of(AuthContext.require(request).user()), q, labId, consumableId, matched, pageNo, pageSize);
        return ApiResponses.ok(body.total(), body, request);
    }
}