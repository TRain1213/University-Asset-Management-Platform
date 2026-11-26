package com.labasset.auth;

import com.labasset.idempotency.IdempotencyInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 鉴权拦截器挂载范围：全部 /api/v1/**。
 *
 * 这里不再用 excludePathPatterns 开洞——放行哪些接口完全由 api-roles.json 的 PUBLIC 规则决定，
 * 避免「代码里放行、配置里写着要鉴权」两处打架。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final IdempotencyInterceptor idempotencyInterceptor;

    public WebConfig(AuthInterceptor authInterceptor, IdempotencyInterceptor idempotencyInterceptor) {
        this.authInterceptor = authInterceptor;
        this.idempotencyInterceptor = idempotencyInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 顺序即执行顺序：先鉴权（含 CSRF），再按幂等键决定「执行 / 回放 / 冲突」。
        registry.addInterceptor(authInterceptor).addPathPatterns("/api/v1/**");
        registry.addInterceptor(idempotencyInterceptor).addPathPatterns("/api/v1/**");
    }
}
