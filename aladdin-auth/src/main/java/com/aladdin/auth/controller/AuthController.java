package com.aladdin.auth.controller;

import com.aladdin.common.core.constant.RedisKeyConstant;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.core.utils.IpUtil;
import com.aladdin.common.core.utils.ServletUtil;
import com.aladdin.common.security.config.SecurityProperties;
import com.aladdin.common.log.entity.LoginLog;
import com.aladdin.common.log.LoginLogService;
import com.aladdin.common.redis.RedisService;
import com.aladdin.common.security.service.LoginUserDetails;
import com.aladdin.common.security.service.SecurityUserDetailsService;
import com.aladdin.common.security.service.TokenService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 认证控制器
 *
 * @author cles
 * @date 2026/05/08
 */
@Slf4j
@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private TokenService tokenService;

    @Autowired(required = false)
    private LoginLogService loginLogService;

    @Autowired
    private RedisService redisService;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private SecurityUserDetailsService userDetailsService;

    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody Map<String, String> loginBody) {
        String username = loginBody.get("username");
        String password = loginBody.get("password");

        // 检查账号是否被锁定
        String lockKey = RedisKeyConstant.ACCOUNT_LOCK + username;
        if (Boolean.TRUE.equals(redisService.hasKey(lockKey))) {
            saveLoginLog(username, null, "0", GlobalErrorCode.ACCOUNT_LOCKED_BY_RETRY.getCode(), "密码错误次数过多，账号已锁定");
            return R.fail(GlobalErrorCode.ACCOUNT_LOCKED_BY_RETRY);
        }

        Authentication authentication;
        try {
            UsernamePasswordAuthenticationToken authenticationToken =
                    new UsernamePasswordAuthenticationToken(username, password);
            // 开发环境免密登录：仅当 aladdin.security.dev-mode=true 时生效。
            // 生产环境默认为 false，admin 必须使用正常密码走 authenticationManager 校验。
            if (securityProperties.isDevMode()
                    && "admin".equals(username)
                    && "000000".equals(password)) {
                log.warn("开发模式免密登录: admin");
                UserDetails devUser = userDetailsService.loadUserByUsername(username);
                if (!devUser.isEnabled()) {
                    saveLoginLog(username, null, "0", GlobalErrorCode.ACCOUNT_DISABLED.getCode(), GlobalErrorCode.ACCOUNT_DISABLED.getMsg());
                    return R.fail(GlobalErrorCode.ACCOUNT_DISABLED);
                }
                authentication = new UsernamePasswordAuthenticationToken(devUser, null, devUser.getAuthorities());
            } else {
                authentication = authenticationManager.authenticate(authenticationToken);
            }
            // 登录成功，清除错误计数
            redisService.delete(RedisKeyConstant.PWD_ERROR_COUNT + username);
        } catch (BadCredentialsException e) {
            log.error("登录失败-密码错误: {}", e.getMessage());
            handlePasswordError(username);
            saveLoginLog(username, null, "0", GlobalErrorCode.LOGIN_PASSWORD_ERROR.getCode(), GlobalErrorCode.LOGIN_PASSWORD_ERROR.getMsg());
            return R.fail(GlobalErrorCode.LOGIN_PASSWORD_ERROR);
        } catch (Exception e) {
            saveLoginLog(username, null, "0", GlobalErrorCode.LOGIN_FAIL_ERROR.getCode(), e.getMessage());
            log.error("登录失败-异常: ", e);
            return R.fail(GlobalErrorCode.LOGIN_FAIL_ERROR);
        }

        // 账号统一到sys_user后，传信纸船/项目管理账号也可匹配到统一账号；
        // 后台管理系统仅允许已分配后台角色的用户登录
        LoginUserDetails loginUser = (LoginUserDetails) authentication.getPrincipal();
        if (loginUser.getRoleKeys() == null || loginUser.getRoleKeys().isEmpty()) {
            saveLoginLog(username, loginUser.getUserId(), "0", GlobalErrorCode.FORBIDDEN.getCode(), "该账号未分配后台管理角色");
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "该账号未分配后台管理角色");
        }

        SecurityContextHolder.getContext().setAuthentication(authentication);

        Map<String, Object> claims = new HashMap<>();
        claims.put("authorities", loginUser.getAuthorities().toString());
        Set<String> permissions = new HashSet<>();
        loginUser.getAuthorities().forEach(a -> permissions.add(a.getAuthority()));
        claims.put("permissions", permissions);
        // 账号统一到sys_user：标识当前登录所属应用与系统用户ID
        claims.put("appCode", TokenService.DEFAULT_APP_CODE);
        claims.put("userType", "sys");
        claims.put("sysUserId", loginUser.getUserId());
        String token = tokenService.createToken(loginUser.getUserId(), loginUser.getUsername(), claims);

        Map<String, Object> data = new HashMap<>();
        data.put("accessToken", token);
        data.put("id", loginUser.getUserId());
        data.put("username", loginUser.getUsername());
        data.put("realName", loginUser.getNickname());
        data.put("roles", loginUser.getRoleKeys());
        data.put("homePath", "/dashboard/analytics");

        saveLoginLog(username, loginUser.getUserId(), "1", GlobalErrorCode.LOGIN_SUCCESS.getCode(), "登录成功");
        return R.ok("登录成功", data);
    }

    /**
     * 处理密码错误，累加错误次数，超过限制则锁定
     */
    private void handlePasswordError(String username) {
        SecurityProperties.Password pwdConfig = securityProperties.getPassword();
        if (!pwdConfig.isEnabled()) {
            return;
        }
        String countKey = RedisKeyConstant.PWD_ERROR_COUNT + username;
        Long errorCount = redisService.increment(countKey);
        if (errorCount != null && errorCount >= pwdConfig.getMaxRetryCount()) {
            String lockKey = RedisKeyConstant.ACCOUNT_LOCK + username;
            redisService.set(lockKey, "1", pwdConfig.getLockDurationMinutes(), TimeUnit.MINUTES);
            redisService.delete(countKey);
            log.warn("用户[{}]密码错误次数超限，账号锁定{}分钟", username, pwdConfig.getLockDurationMinutes());
        } else if (errorCount != null) {
            redisService.expire(countKey, pwdConfig.getLockDurationMinutes(), TimeUnit.MINUTES);
        }
    }

    @PostMapping("/logout")
    public R<Void> logout(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUserDetails) {
            LoginUserDetails loginUser = (LoginUserDetails) authentication.getPrincipal();
            tokenService.removeToken(TokenService.DEFAULT_APP_CODE, loginUser.getUserId());
            saveLoginLog(loginUser.getUsername(), loginUser.getUserId(), "2", GlobalErrorCode.LOGIN_SUCCESS.getCode(), "登出成功");
        }
        SecurityContextHolder.clearContext();
        return R.ok("登出成功", null);
    }

    @GetMapping("/userInfo")
    public R<Map<String, Object>> userInfo() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUserDetails) {
            LoginUserDetails loginUser = (LoginUserDetails) authentication.getPrincipal();
            Map<String, Object> data = new HashMap<>();
            data.put("userId", loginUser.getUserId());
            data.put("username", loginUser.getUsername());
            data.put("realName", loginUser.getNickname());
            data.put("avatar", "");
            data.put("roles", loginUser.getRoleKeys());
            data.put("desc", "");
            data.put("homePath", "/dashboard/analytics");
            return R.ok(data);
        }
        return R.fail("未登录");
    }

    /**
     * 刷新Token
     */
    @PostMapping("/refresh")
    public R<String> refresh(HttpServletRequest request) {
        String bearerToken = request.getHeader(securityProperties.getToken().getHeader());
        String token = null;
        if (bearerToken != null && bearerToken.startsWith(securityProperties.getToken().getPrefix())) {
            token = bearerToken.substring(securityProperties.getToken().getPrefix().length());
        }
        if (token == null || token.isEmpty()) {
            return R.fail(GlobalErrorCode.TOKEN_MISSING);
        }
        String newToken = tokenService.refreshToken(token);
        if (newToken == null) {
            return R.fail(GlobalErrorCode.TOKEN_EXPIRED);
        }
        return R.ok(newToken);
    }

    /**
     * 获取当前用户权限码
     */
    @GetMapping("/codes")
    public R<Set<String>> codes() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUserDetails) {
            LoginUserDetails loginUser = (LoginUserDetails) authentication.getPrincipal();
            Set<String> codes = new HashSet<>();
            loginUser.getAuthorities().forEach(a -> codes.add(a.getAuthority()));
            return R.ok(codes);
        }
        return R.fail("未登录");
    }

    private void saveLoginLog(String loginName, Long userId, String loginType, int code, String message) {
        if (loginLogService == null) {
            return;
        }
        LoginLog loginLog = new LoginLog();
        loginLog.setTraceId(UUID.randomUUID().toString().replace("-", ""));
        loginLog.setLoginName(loginName);
        loginLog.setLoginType(loginType);
        loginLog.setCode(code);
        loginLog.setMessage(message);
        loginLog.setLoginTime(LocalDateTime.now());
        if (userId != null) {
            loginLog.setUserId(userId.intValue());
        }
        HttpServletRequest request = ServletUtil.getRequest();
        if (request != null) {
            loginLog.setLoginIp(IpUtil.getIpAddr(request));
            // 无状态会话下不创建 HttpSession，登录日志用 traceId 关联请求即可
            loginLog.setSessionId(loginLog.getTraceId());
        }
        try {
            loginLogService.save(loginLog);
        } catch (Exception e) {
            log.warn("保存登录日志失败: {}", e.getMessage());
        }
    }
}
