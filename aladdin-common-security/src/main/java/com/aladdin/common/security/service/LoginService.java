package com.aladdin.common.security.service;

import com.aladdin.common.core.context.UserContextHolder;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.config.SecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 登录服务
 *
 * @author cles
 * @date 2026/05/06
 */
@Component
public class LoginService {

    private static final Logger log = LoggerFactory.getLogger(LoginService.class);

    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<SecurityUserDetailsService> userDetailsService;
    private final SecurityProperties securityProperties;

    public LoginService(TokenService tokenService,
                        PasswordEncoder passwordEncoder,
                        ObjectProvider<SecurityUserDetailsService> userDetailsService,
                        SecurityProperties securityProperties) {
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.userDetailsService = userDetailsService;
        this.securityProperties = securityProperties;
    }

    /**
     * 用户名密码登录
     */
    public Map<String, Object> login(String username, String password) {
        UserDetails userDetails;
        try {
            // UserDetailsService 实现在 system 模块；biz 独立运行无此 bean，登录调用将统一走"用户名或密码错误"
            userDetails = userDetailsService.getObject().loadUserByUsername(username);
        } catch (Exception e) {
            log.warn("用户不存在: {}", username);
            throw new BusinessException(GlobalErrorCode.LOGIN_PASSWORD_ERROR, "用户名或密码错误");
        }

        if (!passwordEncoder.matches(password, userDetails.getPassword())) {
            log.warn("密码错误: {}", username);
            throw new BusinessException(GlobalErrorCode.LOGIN_PASSWORD_ERROR, "用户名或密码错误");
        }

        if (!userDetails.isEnabled()) {
            throw new BusinessException(GlobalErrorCode.ACCOUNT_DISABLED, "用户已被禁用");
        }

        LoginUserDetails loginUser = (LoginUserDetails) userDetails;
        Map<String, Object> claims = new HashMap<>();
        Set<String> permissions = new java.util.HashSet<>();
        loginUser.getAuthorities().forEach(a -> permissions.add(a.getAuthority()));
        claims.put("permissions", permissions);
        // 账号统一到sys_user：标识当前登录所属应用与系统用户ID
        claims.put("appCode", TokenService.DEFAULT_APP_CODE);
        claims.put("userType", "sys");
        claims.put("sysUserId", loginUser.getUserId());

        String token = tokenService.createToken(loginUser.getUserId(), loginUser.getUsername(), claims);

        Map<String, Object> result = new HashMap<>();
        result.put("token", token);
        result.put("userId", loginUser.getUserId());
        result.put("username", loginUser.getUsername());
        return result;
    }

    /**
     * 退出登录
     */
    public void logout() {
        Long userId = getCurrentUserId();
        if (userId != null) {
            tokenService.removeToken(getCurrentAppCode(), userId);
        }
        SecurityContextHolder.clearContext();
        UserContextHolder.clear();
    }

    /**
     * 获取当前用户ID
     */
    public static Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof LoginUserDetails) {
            return ((LoginUserDetails) principal).getUserId();
        }
        return null;
    }

    /**
     * 获取当前用户名
     */
    public static String getCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof LoginUserDetails) {
            return ((LoginUserDetails) principal).getUsername();
        }
        return authentication.getName();
    }

    /**
     * 获取当前登录的系统用户ID(sys_user.id)
     * 系统登录时与subject一致；传信纸船/项目管理登录时由Token声明携带
     */
    public static Long getCurrentSysUserId() {
        LoginUserDetails details = currentDetails();
        if (details == null) {
            return null;
        }
        Object value = details.getAttribute("sysUserId");
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value != null) {
            try {
                return Long.parseLong(value.toString());
            } catch (NumberFormatException ignored) {
                // 忽略非法声明
            }
        }
        String userType = getCurrentUserType();
        if (userType == null || "sys".equals(userType)) {
            return details.getUserId();
        }
        return null;
    }

    /**
     * 获取当前登录所属应用编码(system/paper_boat/pm)
     */
    public static String getCurrentAppCode() {
        LoginUserDetails details = currentDetails();
        if (details == null) {
            return null;
        }
        Object value = details.getAttribute("appCode");
        return value == null ? null : value.toString();
    }

    /**
     * 获取当前登录用户类型(sys/paper_boat的biz/pm)
     */
    public static String getCurrentUserType() {
        LoginUserDetails details = currentDetails();
        if (details == null) {
            return null;
        }
        Object value = details.getAttribute("userType");
        return value == null ? null : value.toString();
    }

    /**
     * 当前登录是否具备指定权限(含ROLE_角色)
     */
    public static boolean hasAuthority(String authority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authority == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> authority.equals(a.getAuthority()));
    }

    private static LoginUserDetails currentDetails() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        Object principal = authentication.getPrincipal();
        return principal instanceof LoginUserDetails ? (LoginUserDetails) principal : null;
    }
}
