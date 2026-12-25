package com.aladdin.system.grade.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.common.security.service.TokenService;
import com.aladdin.system.edu.auth.EduOffsets;
import com.aladdin.system.grade.dao.GsClassDao;
import com.aladdin.system.grade.dao.GsUserDao;
import com.aladdin.system.grade.entity.GsClass;
import com.aladdin.system.grade.entity.GsUser;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 成绩系统-认证控制器(gs_user 独立登录，与平台账号相互隔离)
 * /gs/auth/login 加入安全白名单
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/gs/auth")
public class GsAuthController {

    private final GsUserDao gsUserDao;
    private final GsClassDao gsClassDao;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public GsAuthController(GsUserDao gsUserDao, GsClassDao gsClassDao,
                            PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.gsUserDao = gsUserDao;
        this.gsClassDao = gsClassDao;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    /**
     * 成绩系统登录：subject = gs_user.id(500000起)，与平台及其他子系统id空间隔离
     */
    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        if (username == null || username.trim().isEmpty() || password == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST);
        }
        GsUser user = gsUserDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("username").eq(username.trim())));
        if (user == null || !passwordEncoder.matches(password, user.getPassword())) {
            return R.fail(GlobalErrorCode.LOGIN_PASSWORD_ERROR);
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            return R.fail(GlobalErrorCode.ACCOUNT_DISABLED);
        }
        String role = user.getRole() == null ? "student" : user.getRole();
        Map<String, Object> claims = new HashMap<>();
        claims.put("permissions", List.of("gs:" + role));
        // 身份域声明：后续所有鉴权只认 Token 中的 userType，不再用用户ID区间推断
        claims.put("userType", EduOffsets.USER_TYPE_GS);
        String token = tokenService.createToken(user.getId(), user.getUsername(), claims);
        Map<String, Object> data = new HashMap<>();
        data.put("accessToken", token);
        data.put("id", user.getId());
        data.put("username", user.getUsername());
        data.put("realName", user.getRealName());
        data.put("role", role);
        data.put("roles", Collections.singletonList(role));
        data.put("homePath", homePath(role));
        return R.ok("登录成功", data);
    }

    private String homePath(String role) {
        if ("student".equals(role)) {
            return "/app/gs/query";
        }
        if ("teacher".equals(role)) {
            return "/app/gs/score";
        }
        return "/app/gs/class";
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            return R.fail(GlobalErrorCode.UNAUTHORIZED);
        }
        Map<String, Object> data = new HashMap<>();
        if (EduOffsets.isSysUser()) {
            data.put("userId", userId);
            data.put("username", LoginService.getCurrentUsername());
            data.put("realName", "系统管理员");
            data.put("roles", Collections.singletonList("admin"));
            data.put("sysUser", true);
            return R.ok(data);
        }
        if (!EduOffsets.isGsUser()) {
            return R.fail(GlobalErrorCode.FORBIDDEN);
        }
        GsUser user = gsUserDao.selectOneById(userId);
        if (user == null) {
            return R.fail(GlobalErrorCode.UNAUTHORIZED);
        }
        data.put("userId", userId);
        data.put("id", user.getId());
        data.put("username", user.getUsername());
        data.put("realName", user.getRealName());
        data.put("role", user.getRole());
        data.put("roles", Collections.singletonList(user.getRole()));
        data.put("classId", user.getClassId());
        data.put("phone", user.getPhone());
        if (user.getClassId() != null) {
            GsClass clazz = gsClassDao.selectOneById(user.getClassId());
            data.put("className", clazz == null ? "" : clazz.getName());
        }
        return R.ok(data);
    }

    @PostMapping("/logout")
    public R<Void> logout() {
        Long userId = LoginService.getCurrentUserId();
        if (userId != null) {
            tokenService.removeToken(userId);
        }
        return R.ok("登出成功", null);
    }

    /** 自助修改密码 */
    @PostMapping("/password")
    public R<Void> changePassword(@RequestBody Map<String, String> body) {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            return R.fail(GlobalErrorCode.UNAUTHORIZED);
        }
        if (EduOffsets.isSysUser()) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "平台账号请到平台个人中心修改密码");
        }
        GsUser user = gsUserDao.selectOneById(userId);
        if (user == null) {
            return R.fail(GlobalErrorCode.UNAUTHORIZED);
        }
        String oldPassword = body.get("oldPassword");
        String newPassword = body.get("newPassword");
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, user.getPassword())) {
            return R.fail(GlobalErrorCode.LOGIN_PASSWORD_ERROR.getCode(), "原密码不正确");
        }
        if (newPassword == null || newPassword.length() < 6) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "新密码至少6位");
        }
        GsUser update = new GsUser();
        update.setId(user.getId());
        update.setPassword(passwordEncoder.encode(newPassword));
        return gsUserDao.update(update) > 0 ? R.ok("密码已修改", null) : R.fail();
    }
}
