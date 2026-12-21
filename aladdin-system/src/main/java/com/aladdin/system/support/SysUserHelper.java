package com.aladdin.system.support;

import com.aladdin.common.security.service.LoginService;
import com.aladdin.system.dao.SysUserDao;
import com.aladdin.system.entity.SysUser;
import org.springframework.stereotype.Component;

/**
 * 当前登录系统用户辅助
 * 供 OA / WMS 等业务模块获取操作人信息，登录态与 sys_user 一一对应
 *
 * @author cles
 * @date 2026/11/27
 */
@Component
public class SysUserHelper {

    private final SysUserDao sysUserDao;

    public SysUserHelper(SysUserDao sysUserDao) {
        this.sysUserDao = sysUserDao;
    }

    /** 当前登录用户，未登录返回 null */
    public SysUser current() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            return null;
        }
        return sysUserDao.selectOneById(userId);
    }

    public Long currentId() {
        return LoginService.getCurrentUserId();
    }

    /** 操作人展示名：姓名 > 昵称 > 用户名 */
    public String currentName() {
        SysUser user = current();
        if (user == null) {
            return "系统";
        }
        if (user.getRealName() != null && !user.getRealName().isBlank()) {
            return user.getRealName();
        }
        if (user.getNickname() != null && !user.getNickname().isBlank()) {
            return user.getNickname();
        }
        return user.getUsername();
    }
}
