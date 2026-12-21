package com.aladdin.system.pm.controller;

import com.aladdin.common.core.constant.RedisKeyConstant;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.redis.RedisService;
import com.aladdin.common.security.config.SecurityProperties;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.common.security.service.TokenService;
import com.aladdin.system.entity.SysUser;
import com.aladdin.system.pm.dao.PmDeptDao;
import com.aladdin.system.pm.dao.PmUserDao;
import com.aladdin.system.pm.entity.PmDept;
import com.aladdin.system.pm.entity.PmUser;
import com.aladdin.system.service.SysUserAppService;
import com.aladdin.system.service.SysUserService;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 项目管理系统-认证控制器
 * 账号统一到sys_user：pm_user 作为项目管理系统资料表(角色/部门)，通过 sys_user_id 关联。
 * /pm/auth/login 加入安全白名单
 *
 * @author cles
 * @date 2026/11/02
 */
@RestController
@RequestMapping("/pm/auth")
public class PmAuthController {

    private final PmUserDao pmUserDao;
    private final PmDeptDao pmDeptDao;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final SysUserService sysUserService;
    private final SysUserAppService sysUserAppService;
    private final PmAuthHelper auth;
    private final SecurityProperties securityProperties;
    private final RedisService redisService;

    public PmAuthController(PmUserDao pmUserDao, PmDeptDao pmDeptDao,
                            PasswordEncoder passwordEncoder, TokenService tokenService,
                            SysUserService sysUserService, SysUserAppService sysUserAppService,
                            PmAuthHelper auth, SecurityProperties securityProperties,
                            RedisService redisService) {
        this.pmUserDao = pmUserDao;
        this.pmDeptDao = pmDeptDao;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.sysUserService = sysUserService;
        this.sysUserAppService = sysUserAppService;
        this.auth = auth;
        this.securityProperties = securityProperties;
        this.redisService = redisService;
    }

    /**
     * pm用户登录：密码统一校验 sys_user，且需已开通 pm 应用服务
     * subject = 200000 + pm_user.id，claims 携带 sysUserId/appCode/userType
     */
    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        if (username == null || username.trim().isEmpty() || password == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST);
        }
        String loginName = username.trim();
        // 与后台登录保持一致的失败锁定策略，防止 PM 账号被撞库
        String lockKey = RedisKeyConstant.ACCOUNT_LOCK + loginName;
        if (Boolean.TRUE.equals(redisService.hasKey(lockKey))) {
            return R.fail(GlobalErrorCode.ACCOUNT_LOCKED_BY_RETRY);
        }
        PmUser user = pmUserDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("username").eq(loginName)));
        if (user == null) {
            handlePasswordError(loginName);
            return R.fail(GlobalErrorCode.LOGIN_PASSWORD_ERROR);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            return R.fail(GlobalErrorCode.ACCOUNT_DISABLED);
        }
        SysUser sysUser = ensureSysUser(user);
        if (sysUser == null) {
            return R.fail(GlobalErrorCode.LOGIN_FAIL_ERROR.getCode(), "账号数据异常，请联系管理员重置密码");
        }
        if (!checkPassword(sysUser, password)) {
            handlePasswordError(loginName);
            return R.fail(GlobalErrorCode.LOGIN_PASSWORD_ERROR);
        }
        redisService.delete(RedisKeyConstant.PWD_ERROR_COUNT + loginName);
        if (sysUser.getStatus() == null || sysUser.getStatus() != 1) {
            return R.fail(GlobalErrorCode.ACCOUNT_DISABLED);
        }
        if (!sysUserAppService.hasApp(sysUser.getId(), "pm")) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "未开通项目管理系统服务");
        }
        String role = user.getRole() == null ? "dev" : user.getRole();
        Map<String, Object> claims = new HashMap<>();
        claims.put("permissions", List.of("pm:" + role, "pm:list"));
        claims.put("appCode", "pm");
        claims.put("userType", "pm");
        claims.put("sysUserId", sysUser.getId());
        String token = tokenService.createToken(PmAuthHelper.PM_USER_ID_OFFSET + user.getId(), user.getUsername(), claims);
        Map<String, Object> data = new HashMap<>();
        data.put("accessToken", token);
        data.put("id", PmAuthHelper.PM_USER_ID_OFFSET + user.getId());
        data.put("username", user.getUsername());
        data.put("realName", user.getRealName());
        data.put("roles", Collections.singletonList(role));
        data.put("homePath", "/app/pm/dashboard");
        return R.ok("登录成功", data);
    }

    /** 登录失败计数，超过阈值后锁定账号 */
    private void handlePasswordError(String username) {
        SecurityProperties.Password cfg = securityProperties.getPassword();
        if (!cfg.isEnabled()) {
            return;
        }
        String countKey = RedisKeyConstant.PWD_ERROR_COUNT + username;
        Long count = redisService.increment(countKey);
        if (count != null && count >= cfg.getMaxRetryCount()) {
            redisService.set(RedisKeyConstant.ACCOUNT_LOCK + username, "1",
                    cfg.getLockDurationMinutes(), TimeUnit.MINUTES);
            redisService.delete(countKey);
        } else if (count != null) {
            redisService.expire(countKey, cfg.getLockDurationMinutes(), TimeUnit.MINUTES);
        }
    }

    /**
     * 当前登录pm用户信息
     */
    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            return R.fail(GlobalErrorCode.UNAUTHORIZED);
        }
        auth.requirePmApp();
        Map<String, Object> data = new HashMap<>();
        if (auth.isSysUser()) {
            // 平台系统用户：尝试按用户名匹配同名pm用户，作为“我的任务”默认身份
            String sysUsername = LoginService.getCurrentUsername();
            data.put("userId", userId);
            data.put("username", sysUsername);
            data.put("realName", "系统管理员");
            data.put("roles", Collections.singletonList("admin"));
            data.put("sysUser", true);
            if (sysUsername != null && !sysUsername.isEmpty()) {
                PmUser sameName = pmUserDao.selectOneByQuery(QueryWrapper.create()
                        .where(new QueryColumn("username").eq(sysUsername)));
                if (sameName != null) {
                    data.put("id", sameName.getId());
                    data.put("role", sameName.getRole());
                    data.put("realName", sameName.getRealName());
                }
            }
            return R.ok(data);
        }
        if (!"pm".equals(LoginService.getCurrentUserType())) {
            return R.fail(GlobalErrorCode.FORBIDDEN);
        }
        PmUser user = pmUserDao.selectOneById(userId - PmAuthHelper.PM_USER_ID_OFFSET);
        if (user == null) {
            return R.fail(GlobalErrorCode.UNAUTHORIZED);
        }
        data.put("userId", userId);
        data.put("id", user.getId());
        data.put("username", user.getUsername());
        data.put("realName", user.getRealName());
        data.put("role", user.getRole());
        data.put("roles", Collections.singletonList(user.getRole()));
        data.put("email", user.getEmail());
        data.put("phone", user.getPhone());
        if (user.getDeptId() != null) {
            PmDept dept = pmDeptDao.selectOneById(user.getDeptId());
            data.put("deptName", dept == null ? "" : dept.getDeptName());
        }
        return R.ok(data);
    }

    @PostMapping("/logout")
    public R<Void> logout() {
        Long userId = LoginService.getCurrentUserId();
        if (userId != null) {
            tokenService.removeToken(LoginService.getCurrentAppCode(), userId);
        }
        return R.ok("登出成功", null);
    }

    /**
     * 获取pm用户对应的统一账号；历史数据未关联时自动建立关联并开通 pm 服务
     */
    private SysUser ensureSysUser(PmUser pmUser) {
        SysUser sysUser = null;
        if (pmUser.getSysUserId() != null) {
            sysUser = sysUserService.getById(pmUser.getSysUserId());
        }
        boolean needLink = sysUser == null;
        if (sysUser == null) {
            sysUser = sysUserService.getByUsername(pmUser.getUsername());
        }
        if (sysUser == null) {
            // 安全基线：历史明文密码仅在开发环境兼容为默认密码；
            // 生产环境拒绝自动创建统一账号，避免已知口令账号被创建。
            if (!isBCrypt(pmUser.getPassword())) {
                if (!securityProperties.isDevMode()) {
                    return null;
                }
                // 开发环境兼容历史明文密码：加密原密码而不是重置为默认口令
                pmUser.setPassword(passwordEncoder.encode(pmUser.getPassword()));
            }
            sysUser = new SysUser();
            sysUser.setUsername(pmUser.getUsername());
            sysUser.setPassword(pmUser.getPassword());
            sysUser.setNickname(pmUser.getRealName());
            sysUser.setRealName(pmUser.getRealName());
            sysUser.setEmail(pmUser.getEmail());
            sysUser.setPhone(pmUser.getPhone());
            sysUser.setStatus(pmUser.getStatus() == null ? 1 : pmUser.getStatus());
            sysUser.setSys001(LocalDateTime.now());
            sysUser.setSys003(1L);
            sysUser.setSys005(1);
            sysUser.setSys006("pm");
            sysUserService.save(sysUser);
            needLink = true;
        }
        if (needLink || pmUser.getSysUserId() == null) {
            PmUser update = new PmUser();
            update.setId(pmUser.getId());
            update.setSysUserId(sysUser.getId());
            pmUserDao.update(update);
            pmUser.setSysUserId(sysUser.getId());
            sysUserAppService.grant(sysUser.getId(), "pm");
        }
        return sysUser;
    }

    /**
     * 校验密码：BCrypt 直接比对。
     * 明文密码兼容仅在开发环境(dev-mode=true)开启，并自动升级为 BCrypt；生产环境直接拒绝。
     */
    private boolean checkPassword(SysUser sysUser, String rawPassword) {
        String stored = sysUser.getPassword();
        if (stored == null) {
            return false;
        }
        if (isBCrypt(stored)) {
            return passwordEncoder.matches(rawPassword, stored);
        }
        if (!securityProperties.isDevMode() || !stored.equals(rawPassword)) {
            return false;
        }
        SysUser update = new SysUser();
        update.setId(sysUser.getId());
        update.setPassword(passwordEncoder.encode(rawPassword));
        sysUserService.updateById(update);
        return true;
    }

    /**
     * 判断密码是否为 BCrypt 哈希(兼容 $2a$ / $2b$ / $2y$)
     */
    private boolean isBCrypt(String password) {
        if (password == null) {
            return false;
        }
        return password.startsWith("$2a$") || password.startsWith("$2b$") || password.startsWith("$2y$");
    }
}
