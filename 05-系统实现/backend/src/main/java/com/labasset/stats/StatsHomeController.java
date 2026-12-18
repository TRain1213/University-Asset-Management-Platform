package com.labasset.stats;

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
 * 首页汇总与领用统计接口（S40 / API-089、API-091）。
 */
@RestController
@RequestMapping("/api/v1/stats")
public class StatsHomeController {

    private final HomeStatsService homeStatsService;
    private final ItemStatsService itemStatsService;

    public StatsHomeController(HomeStatsService homeStatsService, ItemStatsService itemStatsService) {
        this.homeStatsService = homeStatsService;
        this.itemStatsService = itemStatsService;
    }

    @GetMapping("/home")
    public ResponseEntity<?> home(HttpServletRequest request) {
        HomeStatsView body = homeStatsService.home(scope(request));
        return ApiResponses.ok(body.deviceCount(), body, request);
    }

    @GetMapping("/items")
    public ResponseEntity<?> items(@RequestParam(required = false) String startAt,
                                   @RequestParam(required = false) String endAt,
                                   @RequestParam(required = false) String labId,
                                   @RequestParam(required = false) String consumableId,
                                   @RequestParam(required = false) String itemCode,
                                   @RequestParam(required = false) String categoryId,
                                   HttpServletRequest request) {
        ItemStatsView body = itemStatsService.items(scope(request), startAt, endAt, labId, consumableId, itemCode, categoryId);
        return ApiResponses.ok(body.rows().size(), body, request);
    }

    private AccessScope scope(HttpServletRequest request) {
        return AccessScope.of(AuthContext.require(request).user());
    }
}