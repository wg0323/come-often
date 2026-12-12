package com.comeoften.framework.config;

import com.comeoften.framework.security.AuthContextInterceptor;
import com.comeoften.framework.security.PermissionInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC 拦截器装配。
 *
 * <p>JWT 验签、端隔离、账号状态与会话撤销由 auth-starter 的 Security 链负责，这里只做两件事：
 * 把 AuthPrincipal 桥接成业务 LoginUser（必须先于权限拦截器），以及按 {@code @RequirePerm} 做方法级权限校验。</p>
 *
 * <p>跨域已移除：认证链在 MVC 之前，预检请求没有凭证会被直接拦下，管理后台统一走同域或 Vite proxy。</p>
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private final AuthContextInterceptor authContextInterceptor;

    private final PermissionInterceptor permissionInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authContextInterceptor)
                .addPathPatterns("/api/**");
        registry.addInterceptor(permissionInterceptor)
                .addPathPatterns("/api/app/**", "/api/admin/**", "/api/merchant/**");
    }
}
