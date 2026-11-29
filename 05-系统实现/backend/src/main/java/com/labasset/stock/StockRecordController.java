package com.labasset.stock;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponse;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 库存出入库流水（S33 起用，API-084）。只读，页面在 P22。 */
@RestController
@RequestMapping("/api/v1/stock-records")
public class StockRecordController {

    private final StockRecordService service;

    public StockRecordController(StockRecordService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<StockRecordPageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String labId,
            @RequestParam(required = false) String consumableId,
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String startAt,
            @RequestParam(required = false) String endAt,
            HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        AccessScope scope = AccessScope.of(context.user());
        StockRecordPageView body = service.list(scope,
                new StockRecordQuery(q, labId, consumableId, direction, startAt, endAt), page, size);
        return ApiResponses.ok(scope.userId(), body, request);
    }
}