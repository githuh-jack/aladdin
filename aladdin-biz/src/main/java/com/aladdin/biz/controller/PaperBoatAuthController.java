package com.aladdin.biz.controller;

import com.aladdin.biz.dao.BizLoginLogDao;
import com.aladdin.biz.dao.BizSysUserDao;
import com.aladdin.biz.dao.BizUserDao;
import com.aladdin.biz.entity.BizLoginLog;
import com.aladdin.biz.entity.BizSysUser;
import com.aladdin.biz.entity.BizUser;
import com.aladdin.common.core.constant.RedisKeyConstant;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.core.utils.IpUtil;
import com.aladdin.common.core.utils.ServletUtil;
import com.aladdin.common.redis.RedisService;
import com.aladdin.common.security.config.SecurityProperties;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.common.security.service.LoginUserDetails;
import com.aladdin.common.security.service.TokenService;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 传信纸船认证控制器
 * 账号统一到sys_user：注册/登录统一读写 sys_user，biz_user 仅保留传信纸船业务资料，
 * 注册时默认开通 paper_boat 应用服务
 *
 * @author cles
 * @date 2026/09/24
 */
@Slf4j
@RestController
@RequestMapping("/biz/auth")
public class PaperBoatAuthController {

    private static final String USER_ROLE = "user";

    /** 传信纸船应用编码 */
    private static final String APP_CODE = "paper_boat";

    /** 保留用户名：禁止注册为系统/管理员等敏感名称，防止与后台账号混淆 */
    private static final Set<String> RESERVED_USERNAMES = Set.of(
            "admin", "administrator", "root", "system", "sys", "super", "sa");

    @Autowired
    private BizUserDao bizUserDao;

    @Autowired
    private BizSysUserDao bizSysUserDao;

    @Autowired
    private BizLoginLogDao bizLoginLogDao;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private LoginService loginService;

    @Autowired
    private RedisService redisService;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private com.aladdin.biz.service.RewardService rewardService;

    @Autowired
    private com.aladdin.biz.service.EmailVerifyCodeService emailVerifyCodeService;

    /**
     * 发送邮箱验证码（无需登录，白名单接口）
     * 入参：email / scene（register注册/reset找回密码，默认register）
     */
    @PostMapping("/send-code")
    public R<Void> sendCode(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        String scene = body.get("scene");
        String sceneVal = scene == null || scene.trim().isEmpty() ? "register" : scene.trim().toLowerCase();
        // 统一发送，不暴露邮箱是否已注册，避免账号枚举
        emailVerifyCodeService.sendCode(email, sceneVal);
        return R.ok("验证码已发送，请查收邮箱", null);
    }

    /**
     * 用户注册（传信纸船）
     * 入参：username / password / nickname（笔名，必填） / email（必填） / emailCode（邮箱验证码，必填） / inviteCode（可选）
     */
    @PostMapping("/register")
    @Transactional(rollbackFor = Exception.class)
    public R<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        String nickname = body.get("nickname");
        String email = body.get("email");
        String emailCode = body.get("emailCode");
        String inviteCode = body.get("inviteCode");
        if (username == null || username.trim().isEmpty()
                || password == null || password.trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST);
        }
        if (username.length() < 3 || username.length() > 30) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "用户名长度需在3-30之间");
        }
        // 禁止使用系统保留用户名，避免业务账号与后台管理员身份混淆
        if (RESERVED_USERNAMES.contains(username.trim().toLowerCase(Locale.ROOT))) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "该用户名为系统保留，请更换");
        }
        if (!isStrongPassword(password)) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "密码需10-50位，且包含大小写字母、数字、符号中的至少三类");
        }
        if (nickname == null || nickname.trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "笔名不能为空");
        }
        if (nickname.trim().length() > 30) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "笔名最多30个字符");
        }
        if (email == null || email.trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请输入邮箱");
        }
        if (emailCode == null || emailCode.trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请输入邮箱验证码");
        }
        // 邀请码可选填：填写时仅校验格式
        if (inviteCode != null && !inviteCode.trim().isEmpty()
                && !inviteCode.trim().matches("[A-Za-z0-9]{4,16}")) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "邀请码需为4-16位字母或数字");
        }
        if (getByUsername(username) != null || bizSysUserDao.selectByUsername(username) != null) {
            return R.fail(GlobalErrorCode.DATA_DUPLICATE.getCode(), "用户名已存在");
        }
        // 邮箱验证码强校验（校验通过即失效，防止重放）
        if (!emailVerifyCodeService.verify(email, emailCode, "register")) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "邮箱验证码错误或已过期");
        }
        email = email.trim().toLowerCase();
        // 统一账号：先写入 sys_user，再写 biz_user 业务资料
        String encodedPassword = passwordEncoder.encode(password);
        BizSysUser sysUser = new BizSysUser();
        sysUser.setUsername(username);
        sysUser.setPassword(encodedPassword);
        sysUser.setNickname(nickname.trim());
        sysUser.setRealName(nickname.trim());
        sysUser.setEmail(email);
        sysUser.setPhone("");
        sysUser.setInviteCode(inviteCode == null ? "" : inviteCode.trim().toUpperCase());
        sysUser.setStatus(1);
        sysUser.setSys001(LocalDateTime.now());
        sysUser.setSys003(1L);
        sysUser.setSys005(1);
        sysUser.setSys006("biz");
        try {
            bizSysUserDao.insert(sysUser);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            return R.fail(GlobalErrorCode.DATA_DUPLICATE.getCode(), "用户名已存在");
        }
        // 注册即默认开通本应用服务
        grantApp(sysUser.getId(), APP_CODE);
        BizUser user = new BizUser();
        user.setUsername(username);
        user.setPassword(encodedPassword);
        user.setNickname(nickname.trim());
        user.setInviteCode(inviteCode == null ? "" : inviteCode.trim().toUpperCase());
        user.setEmail(email == null ? "" : email);
        user.setPhone("");
        user.setAvatar("");
        user.setCoins(0);
        user.setCreditScore(100);
        user.setStatus(1);
        user.setSysUserId(sysUser.getId());
        user.setSys001(LocalDateTime.now());
        user.setSys005(1);
        user.setSys006("biz");
        // 唯一编号：6位，从101322起，每个新用户在上一个最大编号基础上+3~100(唯一键冲突则重试)
        for (int i = 0; i < 5; i++) {
            Long maxNo = bizUserDao.selectMaxUserNo();
            long base = maxNo == null ? 101321L : maxNo;
            user.setUserNo(base + 3 + java.util.concurrent.ThreadLocalRandom.current().nextLong(98));
            try {
                bizUserDao.insert(user);
                break;
            } catch (org.springframework.dao.DuplicateKeyException e) {
                if (i == 4) {
                    throw e;
                }
            }
        }
        // 注册奖励：发放欢迎铜钱(并创建 biz_coin 账户)
        rewardService.onRegistered(user.getId());
        log.info("传信纸船用户注册成功: {}", username);
        Map<String, Object> data = new HashMap<>();
        data.put("id", user.getId());
        data.put("username", user.getUsername());
        return R.ok("注册成功", data);
    }

    /**
     * 用户登录（传信纸船）：从 biz_user 校验，签发与 /auth/login 相同形状的token
     */
    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody Map<String, String> loginBody) {
        String username = loginBody.get("username");
        String password = loginBody.get("password");
        if (username == null || password == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST);
        }
        // 检查账号是否被锁定
        String lockKey = RedisKeyConstant.ACCOUNT_LOCK + username;
        if (Boolean.TRUE.equals(redisService.hasKey(lockKey))) {
            insertLoginLog(null, username, "0", GlobalErrorCode.ACCOUNT_LOCKED_BY_RETRY.getCode(), "密码错误次数过多，账号已锁定");
            return R.fail(GlobalErrorCode.ACCOUNT_LOCKED_BY_RETRY);
        }
        BizUser user = getByUsername(username);
        if (user == null) {
            handlePasswordError(username);
            insertLoginLog(null, username, "0",
                    GlobalErrorCode.LOGIN_PASSWORD_ERROR.getCode(), GlobalErrorCode.LOGIN_PASSWORD_ERROR.getMsg());
            return R.fail(GlobalErrorCode.LOGIN_PASSWORD_ERROR);
        }
        // 账号统一：密码统一校验 sys_user
        BizSysUser sysUser = ensureSysUser(user);
        if (!checkPassword(sysUser, password)) {
            handlePasswordError(username);
            insertLoginLog(user.getId(), username, "0",
                    GlobalErrorCode.LOGIN_PASSWORD_ERROR.getCode(), GlobalErrorCode.LOGIN_PASSWORD_ERROR.getMsg());
            return R.fail(GlobalErrorCode.LOGIN_PASSWORD_ERROR);
        }
        if ((user.getStatus() == null || user.getStatus() != 1)
                || (sysUser.getStatus() == null || sysUser.getStatus() != 1)) {
            insertLoginLog(user.getId(), username, "0", GlobalErrorCode.ACCOUNT_DISABLED.getCode(), GlobalErrorCode.ACCOUNT_DISABLED.getMsg());
            return R.fail(GlobalErrorCode.ACCOUNT_DISABLED);
        }
        // 应用服务需处于开通状态
        if (!hasApp(sysUser.getId(), APP_CODE)) {
            insertLoginLog(user.getId(), username, "0", GlobalErrorCode.FORBIDDEN.getCode(), "未开通传信纸船应用服务");
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "未开通传信纸船应用服务");
        }
        // permissions 声明必填：避免 JwtAuthenticationFilter 按用户名回查 sys_user
        LoginUserDetails loginUser = new LoginUserDetails(user.getId(), user.getUsername(), user.getNickname(),
                user.getPassword(), user.getStatus(), Collections.singleton("ROLE_" + USER_ROLE),
                Collections.singleton(USER_ROLE));
        Map<String, Object> claims = new HashMap<>();
        claims.put("permissions", List.of("ROLE_" + USER_ROLE));
        // 账号统一到sys_user：标识所属应用/系统用户ID/用户类型
        claims.put("appCode", APP_CODE);
        claims.put("userType", "biz");
        claims.put("sysUserId", sysUser.getId());
        String token = tokenService.createToken(loginUser.getUserId(), loginUser.getUsername(), claims);
        // 登录成功，清除错误计数
        redisService.delete(RedisKeyConstant.PWD_ERROR_COUNT + username);
        Map<String, Object> data = new HashMap<>();
        data.put("accessToken", token);
        data.put("id", loginUser.getUserId());
        data.put("username", loginUser.getUsername());
        data.put("realName", loginUser.getNickname());
        data.put("roles", Collections.singletonList(USER_ROLE));
        data.put("homePath", "/home");
        insertLoginLog(user.getId(), username, "1", GlobalErrorCode.LOGIN_SUCCESS.getCode(), "登录成功");
        return R.ok("登录成功", data);
    }

    @PostMapping("/logout")
    public R<Void> logout() {
        loginService.logout();
        return R.ok("登出成功", null);
    }

    /**
     * 找回密码（无需登录，白名单接口）：邮箱验证码校验通过后重置密码
     * 入参：email / emailCode / newPassword
     */
    @PostMapping("/reset-password")
    public R<Void> resetPassword(@RequestBody Map<String, String> body) {
        String email = body.get("email");
        String emailCode = body.get("emailCode");
        String newPassword = body.get("newPassword");
        if (email == null || email.trim().isEmpty() || emailCode == null || emailCode.trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请输入邮箱和验证码");
        }
        if (!isStrongPassword(newPassword)) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "新密码需10-50位，且包含大小写字母、数字、符号中的至少三类");
        }
        // 验证码按 scene=reset 校验（校验通过即失效，防止重放）
        if (!emailVerifyCodeService.verify(email, emailCode, "reset")) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "邮箱验证码错误或已过期");
        }
        BizUser user = getByEmail(email);
        if (user == null) {
            // 统一提示，避免通过重置结果枚举邮箱是否注册
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "邮箱验证码错误或已过期");
        }
        // 统一账号：重置 sys_user 密码，biz_user 保留同值兼容
        BizSysUser sysUser = ensureSysUser(user);
        String encodedPassword = passwordEncoder.encode(newPassword);
        sysUser.setPassword(encodedPassword);
        bizSysUserDao.update(sysUser);
        user.setPassword(encodedPassword);
        bizUserDao.update(user);
        log.info("传信纸船用户[{}]通过邮箱验证码重置密码", user.getUsername());
        return R.ok("密码重置成功，请使用新密码登录", null);
    }

    /**
     * 当前登录用户信息（形状与原 /system/user/info 一致，供前端刷新用户态）
     */
    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        BizUser user = bizUserDao.selectOneById(userId);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("userId", user.getId());
        data.put("userNo", user.getUserNo());
        data.put("username", user.getUsername());
        data.put("realName", user.getNickname());
        data.put("avatar", user.getAvatar());
        data.put("starCount", user.getStarCount() == null ? 0 : user.getStarCount());
        data.put("roles", Collections.singletonList(USER_ROLE));
        return R.ok(data);
    }

    /** 密码强度：10-50位，且至少包含大小写字母、数字、符号中的三类 */
    private boolean isStrongPassword(String password) {
        if (password == null || password.length() < 10 || password.length() > 50) {
            return false;
        }
        int classes = 0;
        if (password.matches(".*[a-z].*")) {
            classes++;
        }
        if (password.matches(".*[A-Z].*")) {
            classes++;
        }
        if (password.matches(".*\\d.*")) {
            classes++;
        }
        if (password.matches(".*[^A-Za-z0-9].*")) {
            classes++;
        }
        return classes >= 3;
    }

    private BizUser getByUsername(String username) {
        return bizUserDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("username").eq(username)));
    }

    /**
     * 获取传信纸船用户对应的统一账号；历史数据未关联时自动建立关联并开通应用服务
     */
    private BizSysUser ensureSysUser(BizUser bizUser) {
        BizSysUser sysUser = null;
        if (bizUser.getSysUserId() != null) {
            sysUser = bizSysUserDao.selectOneById(bizUser.getSysUserId());
        }
        boolean needLink = sysUser == null;
        if (sysUser == null) {
            sysUser = bizSysUserDao.selectByUsername(bizUser.getUsername());
        }
        if (sysUser == null) {
            sysUser = new BizSysUser();
            sysUser.setUsername(bizUser.getUsername());
            // 历史明文密码直接加密后沿用；密码为空时生成随机口令，避免出现已知默认口令
            String storedPassword = bizUser.getPassword();
            if (isBCrypt(storedPassword)) {
                sysUser.setPassword(storedPassword);
            } else if (storedPassword != null && !storedPassword.isBlank()) {
                sysUser.setPassword(passwordEncoder.encode(storedPassword));
            } else {
                sysUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
            }
            sysUser.setNickname(bizUser.getNickname());
            sysUser.setRealName(bizUser.getRealName());
            sysUser.setEmail(bizUser.getEmail());
            sysUser.setPhone(bizUser.getPhone());
            sysUser.setInviteCode(bizUser.getInviteCode());
            sysUser.setStatus(bizUser.getStatus() == null ? 1 : bizUser.getStatus());
            sysUser.setSys001(LocalDateTime.now());
            sysUser.setSys003(1L);
            sysUser.setSys005(1);
            sysUser.setSys006("biz");
            bizSysUserDao.insert(sysUser);
            needLink = true;
        }
        if (needLink || bizUser.getSysUserId() == null) {
            try {
                BizUser update = new BizUser();
                update.setId(bizUser.getId());
                update.setSysUserId(sysUser.getId());
                bizUserDao.update(update);
                bizUser.setSysUserId(sysUser.getId());
            } catch (Exception e) {
                log.warn("回填biz_user.sys_user_id失败(请检查表结构): {}", e.getMessage());
            }
            grantApp(sysUser.getId(), APP_CODE);
        }
        return sysUser;
    }

    /**
     * 校验密码：sys_user 为BCrypt时直接比对；开发环境明文密码兼容并自动升级为BCrypt
     */
    private boolean checkPassword(BizSysUser sysUser, String rawPassword) {
        String stored = sysUser.getPassword();
        if (stored == null) {
            return false;
        }
        if (isBCrypt(stored)) {
            return passwordEncoder.matches(rawPassword, stored);
        }
        if (!stored.equals(rawPassword)) {
            return false;
        }
        BizSysUser update = new BizSysUser();
        update.setId(sysUser.getId());
        update.setPassword(passwordEncoder.encode(rawPassword));
        bizSysUserDao.update(update);
        return true;
    }

    /** 是否已开通指定应用服务 */
    private boolean hasApp(Long sysUserId, String appCode) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_user_app WHERE user_id = ? AND app_code = ? AND status = 1 AND sys005 = 1",
                Integer.class, sysUserId, appCode);
        return count != null && count > 0;
    }

    /** 开通应用服务(幂等，含历史关闭行恢复) */
    private void grantApp(Long sysUserId, String appCode) {
        jdbcTemplate.update("INSERT INTO sys_user_app (user_id, app_code, status, sys001, sys005) " +
                        "VALUES (?, ?, 1, NOW(), 1) " +
                        "ON DUPLICATE KEY UPDATE status = 1, sys005 = 1, sys002 = NOW()",
                sysUserId, appCode);
    }

    private boolean isBCrypt(String password) {
        return password != null && password.startsWith("$2a$");
    }

    /** 按邮箱查用户（MySQL默认排序规则不区分大小写；邮箱为空串时不命中） */
    private BizUser getByEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            return null;
        }
        return bizUserDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("email").eq(email.trim().toLowerCase())));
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
            log.warn("传信纸船用户[{}]密码错误次数超限，账号锁定{}分钟", username, pwdConfig.getLockDurationMinutes());
        } else if (errorCount != null) {
            redisService.expire(countKey, pwdConfig.getLockDurationMinutes(), TimeUnit.MINUTES);
        }
    }

    /** 写传信纸船登录日志（biz_login_log，后台登录日志页可见） */
    private void insertLoginLog(Long userId, String loginName, String loginType, int code, String message) {
        try {
            BizLoginLog loginLog = new BizLoginLog();
            loginLog.setUserId(userId);
            loginLog.setUserName(loginName);
            loginLog.setLoginName(loginName);
            loginLog.setLoginType(loginType);
            loginLog.setCode(code);
            loginLog.setMessage(message);
            loginLog.setLoginTime(LocalDateTime.now());
            HttpServletRequest request = ServletUtil.getRequest();
            if (request != null) {
                loginLog.setLoginIp(IpUtil.getIpAddr(request));
            }
            loginLog.setSys005(1);
            loginLog.setSys006("biz");
            bizLoginLogDao.insert(loginLog);
        } catch (Exception e) {
            log.warn("保存传信纸船登录日志失败: {}", e.getMessage());
        }
    }
}
