package com.labasset.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 接口路径—允许角色的固定规则（S11 简化口径）。
 *
 * 规则来自 classpath:security/api-roles.json，启动时一次性加载到内存；不建权限配置表、不做动态授权。
 * 匹配不到的请求一律按「默认拒绝」处理——新增接口必须同时补规则，否则调用方拿到 403。
 */
@Component
public class PermissionRegistry {

    /** 规则里的通配占位，不参与角色判断。 */
    public static final String PUBLIC = "PUBLIC";

    private final List<Rule> rules;
    private final AntPathMatcher matcher = new AntPathMatcher();

    public PermissionRegistry(ObjectMapper objectMapper,
                              @Value("${labasset.security.roles-file:classpath:security/api-roles.json}") Resource resource) throws IOException {
        try (InputStream in = resource.getInputStream()) {
            RulesFile file = objectMapper.readValue(in, RulesFile.class);
            List<Rule> compiled = new ArrayList<>();
            if (file != null && file.rules() != null) {
                for (RuleFile item : file.rules()) {
                    if (item.method() == null || item.path() == null || item.roles() == null) {
                        continue;
                    }
                    compiled.add(new Rule(
                            item.id(),
                            item.method().toUpperCase(Locale.ROOT),
                            item.path(),
                            Set.copyOf(item.roles())));
                }
            }
            this.rules = List.copyOf(compiled);
        }
    }

    public int size() {
        return rules.size();
    }

    /** 精确方法 + Ant 路径匹配；路径里的 {id} 按 * 处理。 */
    public Optional<Rule> match(String method, String path) {
        String normalized = normalize(path);
        String verb = method == null ? "" : method.toUpperCase(Locale.ROOT);
        for (Rule rule : rules) {
            if (!rule.method().equals(verb)) {
                continue;
            }
            if (matcher.match(rule.pattern(), normalized)) {
                return Optional.of(rule);
            }
        }
        return Optional.empty();
    }

    /**
     * 规则文件里的路径相对 /api/v1（例如 /auth/login），而拦截器拿到的是完整请求 URI。
     * 这里统一剥掉 API 前缀，两边才在同一坐标系里比较。
     */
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

    public record Rule(String id, String method, String pattern, Set<String> roles) {

        public boolean isPublic() {
            return roles.contains(PUBLIC);
        }

        public boolean allows(String role) {
            return roles.contains(role);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RulesFile(String defaultPolicy, List<RuleFile> rules) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RuleFile(String id, String method, String path, List<String> roles) {

        Set<String> roleSet() {
            return new LinkedHashSet<>(roles);
        }
    }
}
