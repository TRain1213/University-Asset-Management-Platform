package com.labasset.ledger;

import com.fasterxml.jackson.databind.JsonNode;
import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.common.ApiResponses;
import com.labasset.common.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 台账接口（S37 / R21）：设备台账与耗材台账共用同一组接口，页面按业务对象分成两页。
 *
 * <p>没有新增/删除端点——台账条目由设备登记、耗材建档时同事务自动创建，删除主数据时连带删除。
 */
@RestController
@RequestMapping("/api/v1/ledger-entries")
public class LedgerController {

    private final LedgerService service;

    public LedgerController(LedgerService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") String page,
                                  @RequestParam(defaultValue = "20") String size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String assetType,
                                  @RequestParam(required = false) String categoryId,
                                  HttpServletRequest request) {
        long pageNo = LedgerService.parsePositive(page, "page", 1);
        long pageSize = LedgerService.parseSize(size, 20);
        LedgerEntryPageView body = service.list(scope(request),
                new LedgerQuery(q, labId, assetType, categoryId), pageNo, pageSize);
        return ApiResponses.ok(body.total(), body, request);
    }

    @GetMapping("/{entryId}")
    public ResponseEntity<?> get(@PathVariable String entryId, HttpServletRequest request) {
        long id = LedgerService.parsePositive(entryId, "entryId", 0);
        return ApiResponses.ok(id, service.get(scope(request), id), request);
    }

    @PutMapping("/{entryId}")
    public ResponseEntity<?> update(@PathVariable String entryId,
                                    @RequestBody JsonNode body,
                                    HttpServletRequest request) {
        long id = LedgerService.parsePositive(entryId, "entryId", 0);
        String requestId = requestId(request);
        LedgerEntryView view = service.update(scope(request), id, body, requestId);
        return ApiResponses.ok(id, view, request);
    }

    private static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? null : value.toString();
    }

    private AccessScope scope(HttpServletRequest request) {
        return AccessScope.of(AuthContext.require(request).user());
    }
}