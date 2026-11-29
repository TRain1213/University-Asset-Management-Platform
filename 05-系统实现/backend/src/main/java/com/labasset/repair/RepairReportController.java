package com.labasset.repair;

import com.labasset.auth.AccessScope;
import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.RequestIdFilter;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报修单端点（S29）：列表、提交、详情。处理与结果在 S30。
 */
@RestController
@RequestMapping("/api/v1/repair-reports")
public class RepairReportController {

    private final RepairReportService service;

    public RepairReportController(RepairReportService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(required = false) String q,
                                  @RequestParam(required = false) String labId,
                                  @RequestParam(required = false) String status,
                                  @RequestParam(required = false) String deviceId,
                                  @RequestParam(required = false) String unfinished,
                                  HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        RepairReportPageView body = service.list(scope(context),
                new RepairReportQuery(q, labId, status, deviceId, unfinished), page, size);
        return ApiResponses.ok(body.total(), body, request);
    }

    @PostMapping
    public ResponseEntity<?> create(@Valid @RequestBody RepairReportCreateRequest body,
                                    HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        RepairReportView created = service.create(scope(context), body, requestId(request));
        return ApiResponses.ok(Long.parseLong(created.id()), created, request);
    }

    @GetMapping("/{reportId}")
    public ResponseEntity<?> get(@PathVariable String reportId, HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        RepairReportView body = service.get(scope(context), RepairReportService.parseId(reportId, "报修单"));
        return ApiResponses.ok(Long.parseLong(body.id()), body, request);
    }

    @PostMapping("/{reportId}/processing")
    public ResponseEntity<?> startProcessing(@PathVariable String reportId,
                                             @Valid @RequestBody RepairProgressRequest body,
                                             HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        RepairReportView view = service.startProcessing(scope(context),
                RepairReportService.parseId(reportId, "报修单"), body, requestId(request));
        return ApiResponses.ok(Long.parseLong(view.id()), view, request);
    }

    @PostMapping("/{reportId}/result")
    public ResponseEntity<?> recordResult(@PathVariable String reportId,
                                          @Valid @RequestBody RepairFinalRequest body,
                                          HttpServletRequest request) {
        SessionContext context = AuthContext.require(request);
        RepairReportView view = service.recordResult(scope(context),
                RepairReportService.parseId(reportId, "报修单"), body, requestId(request));
        return ApiResponses.ok(Long.parseLong(view.id()), view, request);
    }

    private static AccessScope scope(SessionContext context) {
        return AccessScope.of(context.user());
    }

    private static String requestId(HttpServletRequest request) {
        Object value = request.getAttribute(RequestIdFilter.ATTRIBUTE);
        return value == null ? null : value.toString();
    }
}