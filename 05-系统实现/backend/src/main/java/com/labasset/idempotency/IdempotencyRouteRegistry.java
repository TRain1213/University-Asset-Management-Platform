package com.labasset.idempotency;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 「哪些写接口需要 Idempotency-Key」的固定清单（S13）。
 *
 * 清单由 api-index.json 的 idempotencyRequired 生成（41 条），认证四件套不在其中——它们不带业务幂等键。
 * 未登记的写接口不强制要求幂等键，但登记了就必须带；漏带按 400 处理，不静默放行。
 */
@Component
public class IdempotencyRouteRegistry {

    private final List<Route> routes;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public IdempotencyRouteRegistry(ObjectMapper objectMapper,
                                    @Value("${labasset.idempotency.rules-file:classpath:security/api-idempotency.json}") Resource resource)
            throws IOException {
        try (InputStream in = resource.getInputStream()) {
            RulesFile file = objectMapper.readValue(in, RulesFile.class);
            List<Route> compiled = new ArrayList<>();
            if (file != null && file.routes() != null) {
                for (RouteFile item : file.routes()) {
                    if (item.method() == null || item.path() == null) {
                        continue;
                    }
                    compiled.add(new Route(item.id(), item.method().toUpperCase(Locale.ROOT), item.path()));
                }
            }
            this.routes = List.copyOf(compiled);
        }
    }

    public int size() {
        return routes.size();
    }

    public Optional<Route> match(String method, String path) {
        String normalized = normalize(path);
        String verb = method == null ? "" : method.toUpperCase(Locale.ROOT);
        for (Route route : routes) {
            if (route.method().equals(verb) && matcher.match(route.path(), normalized)) {
                return Optional.of(route);
            }
        }
        return Optional.empty();
    }

    private String normalize(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        String value = path.trim();
        if (value.startsWith("/api/v1")) {
            value = value.substring("/api/v1".length());
        }
        if (value.isEmpty()) {
            return "/";
        }
        if (!value.startsWith("/")) {
            value = "/" + value;
        }
        while (value.length() > 1 && value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    /** path 是模板（如 /device-applications/{applyId}/review），落库的 action_route 用它。 */
    public record Route(String id, String method, String path) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RulesFile(String defaultPolicy, Integer retentionHours, List<RouteFile> routes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RouteFile(String id, String method, String path) {
    }
}
