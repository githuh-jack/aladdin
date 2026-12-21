package com.aladdin.common.core.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.Arrays;
import java.util.List;

/**
 * 跨域配置。
 * <p>
 * 安全基线：
 * 1. 仅允许配置白名单内的 Origin，禁止使用通配符；
 * 2. 接口采用 Authorization 头认证、不使用 Cookie，因此关闭 allowCredentials；
 * 3. 生产环境通过环境变量 ALADDIN_CORS_ALLOWED_ORIGINS 配置真实前端域名。
 *
 * @author cles
 * @date 2026/04/30
 */
@Configuration
public class CorsConfig {

    /** 允许跨域的前端 Origin 列表(逗号分隔) */
    @Value("${aladdin.cors.allowed-origins:http://localhost:5999,http://127.0.0.1:5999,http://localhost:5173,http://127.0.0.1:5173}")
    private String allowedOrigins;

    @Bean
    public CorsFilter corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        // 使用 Authorization 头而非 Cookie，无需携带跨域凭证
        config.setAllowCredentials(false);
        config.setAllowedOrigins(parseOrigins());
        config.addAllowedHeader("*");
        config.addAllowedMethod("*");
        // 暴露 Token 刷新响应头，供前端在跨域场景读取
        config.addExposedHeader("Authorization");
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }

    /**
     * 解析配置的 Origin 白名单，自动忽略空白项
     */
    private List<String> parseOrigins() {
        return Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
    }
}
