package com.aladdin.common.security.config;

import com.aladdin.common.security.handler.SecurityExceptionHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * 安全模块自动配置。
 * 说明：admin 的权限不再通过"用户名/角色直接跳过 @PreAuthorize"实现，
 * 而是由 SysUserDetailsService 加载全部权限，统一走 Spring Security 的权限决策。
 */
@Configuration
@ConditionalOnProperty(prefix = "aladdin.security", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(SecurityProperties.class)
@Import({
        SecurityConfig.class,
        SecurityExceptionHandler.class
})
public class SecurityAutoConfiguration {
}
