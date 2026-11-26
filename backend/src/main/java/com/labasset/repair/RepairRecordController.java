package com.labasset.repair;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 维修记录端点（S30，API-066/067）。只读——结果由报修单的 `/result` 动作产生。
 */
@RestController
@RequestMapping("/api/v1/repair-records")
public class RepairRecordController {

    private final RepairReportService service;

    public RepairRecordController(RepairReportService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String deviceId,
                                  @RequestParam(required = false) String result,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        RepairRecordPageView body = service.listRecords(AccessScope.of(context.user()),
                new RepairRecordQuery(q, labId, deviceId, result), page, size);
        return ApiResponses.ok(body.total(), body, request);
    }

    @GetMapping("/{recordId}")
    public ResponseEntity<?> get(@PathVariable String recordId, HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        RepairRecordView body = service.getRecord(AccessScope.of(context.user()),
                RepairReportService.parseId(recordId, "维修记录"));
        return ApiResponses.ok(Long.parseLong(body.id()), body, request);
    }
}