package com.aladdin.system.security;

import com.aladdin.common.security.service.LoginUserDetails;
import com.aladdin.common.security.service.SecurityUserDetailsService;
import com.aladdin.system.entity.SysUser;
import com.aladdin.system.service.SysUserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Set;

@Service
public class SysUserDetailsService implements SecurityUserDetailsService {

    private static final Logger log = LoggerFactory.getLogger(SysUserDetailsService.class);

    private final SysUserService sysUserService;

    public SysUserDetailsService(SysUserService sysUserService) {
        this.sysUserService = sysUserService;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // 获取用户
        SysUser user = sysUserService.getByUsername(username);
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在：" + username);
        }

        // 安全基线：数据库中的密码必须是 BCrypt 格式。
        // 历史上存在"非 BCrypt 自动重置为 123456"的后门逻辑，已移除；
        // 发现明文或异常编码的密码时直接拒绝登录，由管理员重置密码后再使用。
        if (!isBCrypt(user.getPassword())) {
            log.warn("用户[{}]密码不是BCrypt格式，拒绝登录，请管理员重置密码", username);
            throw new UsernameNotFoundException("用户名或密码错误");
        }

        Set<String> permissions = new HashSet<>();
        Set<String> roleKeys = sysUserService.getRoleKeysByUserId(user.getId());
        for (String roleKey : roleKeys) {
            if (roleKey != null && !roleKey.trim().isEmpty()) {
                permissions.add("ROLE_" + roleKey);
            }
        }

        // 超级管理员(admin)直接加载系统中所有权限标识，无需逐一分配
        boolean isAdmin = "admin".equals(user.getUsername()) || roleKeys.contains("admin");
        Set<String> perms = isAdmin
                ? sysUserService.getAllPerms()
                : sysUserService.getPermsByUserId(user.getId());
        for (String perm : perms) {
            if (perm != null && !perm.trim().isEmpty()) {
                permissions.add(perm);
            }
        }

        LoginUserDetails userDetails = new LoginUserDetails(user.getId(), user.getUsername(), user.getNickname(),
                user.getPassword(), user.getStatus(), permissions, roleKeys);
        // 设置租户ID到用户属性
        if (user.getTenantId() != null) {
            userDetails.setAttribute("tenantId", user.getTenantId());
        }
        return userDetails;
    }

    /**
     * 判断是否为 BCrypt 密码哈希（兼容 $2a$ / $2b$ / $2y$ 三种前缀）
     */
    private boolean isBCrypt(String password) {
        if (password == null || password.length() < 4) {
            return false;
        }
        return password.startsWith("$2a$") || password.startsWith("$2b$") || password.startsWith("$2y$");
    }
}
