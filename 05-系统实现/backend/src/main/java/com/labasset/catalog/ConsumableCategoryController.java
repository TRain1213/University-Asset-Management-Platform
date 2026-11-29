package com.labasset.catalog;

import com.labasset.auth.AuthContext;
import com.labasset.auth.SessionContext;
import com.labasset.common.ApiResponse;
import com.labasset.common.ApiResponses;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 耗材类别（S16）。
 *
 * 角色级授权在 api-roles.json：维护只给 ASSET_ADMIN，SYSTEM_ADMIN 只读，USER 只能看 options。
 * 全局共享，没有 lab 隔离；与另一套分类各自独立，不合并成一个「分类管理」入口。
 */
@RestController
@RequestMapping("/api/v1/consumable-categories")
public class ConsumableCategoryController {

    private final CategoryService categoryService;

    public ConsumableCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<CategoryPageView>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            HttpServletRequest request) {
        return ApiResponses.ok(actorId(request),
                categoryService.list(CategoryService.Kind.CONSUMABLE, q, status, page, size), request);
    }

    @GetMapping("/options")
    public ResponseEntity<ApiResponse<CategoryOptionPageView>> options(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String q,
            HttpServletRequest request) {
        return ApiResponses.ok(actorId(request),
                categoryService.options(CategoryService.Kind.CONSUMABLE, q, page, size), request);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<CategoryView>> get(@PathVariable long id, HttpServletRequest request) {
        return ApiResponses.ok(actorId(request), categoryService.get(CategoryService.Kind.CONSUMABLE, id), request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<CategoryView>> create(@Valid @RequestBody CategoryCreateRequest body,
                                                            HttpServletRequest request) {
        long actorId = actorId(request);
        return ApiResponses.ok(actorId, categoryService.create(CategoryService.Kind.CONSUMABLE, body, actorId), request);
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<CategoryView>> update(@PathVariable long id,
                                                            @Valid @RequestBody CategoryWriteRequest body,
                                                            HttpServletRequest request) {
        return ApiResponses.ok(actorId(request), categoryService.update(CategoryService.Kind.CONSUMABLE, id, body), request);
    }

    @PutMapping(value = "/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ApiResponse<CategoryView>> setStatus(@PathVariable long id,
                                                               @Valid @RequestBody CatalogStatusRequest body,
                                                               HttpServletRequest request) {
        return ApiResponses.ok(actorId(request),
                categoryService.setStatus(CategoryService.Kind.CONSUMABLE, id, body.status()), request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(@PathVariable long id,
                                                                  HttpServletRequest request) {
        categoryService.delete(CategoryService.Kind.CONSUMABLE, id);
        return ApiResponses.ok(actorId(request),
                Map.of("deleted", true, "id", String.valueOf(id)), request);
    }

    private SessionContext actor(HttpServletRequest request) {
        return AuthContext.require(request);
    }

    private long actorId(HttpServletRequest request) {
        return actor(request).user().getId();
    }
}
