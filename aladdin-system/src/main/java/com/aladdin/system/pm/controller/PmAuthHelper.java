package com.aladdin.system.pm.controller;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.system.pm.dao.PmUserDao;
import com.aladdin.system.pm.entity.PmUser;
import com.aladdin.system.service.SysUserAppService;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Component;

/**
 * 项目管理系统-身份辅助
 * 账号统一到sys_user：pm_user 仅作为项目管理系统内的资料/角色表，通过 sys_user_id 关联。
 * pm 登录态 subject = 200000 + pm_user.id；系统登录(subject=sys_user.id)通过 Token 中的 userType 区分。
 * 后台管理人员需开通 pm 应用服务后才能进入项目管理系统；超管不受限。
 *
 * @author cles
 * @date 2026/11/02
 */
@Component
public class PmAuthHelper {

    /** pm_user id 在登录态中的偏移量(与 sys_user/biz_user 的 id 空间隔离) */
    public static final long PM_USER_ID_OFFSET = 200_000L;

    private final PmUserDao pmUserDao;
    private final SysUserAppService sysUserAppService;

    public PmAuthHelper(PmUserDao pmUserDao, SysUserAppService sysUserAppService) {
        this.pmUserDao = pmUserDao;
        this.sysUserAppService = sysUserAppService;
    }

    /** 当前登录是否为平台系统用户(sys_user) */
    public boolean isSysUser() {
        return "sys".equals(LoginService.getCurrentUserType());
    }

    /** 当前登录是否为传信纸船终端用户 */
    public boolean isBizUser() {
        return "biz".equals(LoginService.getCurrentUserType());
    }

    /**
     * 当前登录是否允许访问项目管理接口。
     * 供 @PreAuthorize 使用：不抛异常，仅返回布尔值。
     * 规则：超级管理员直接放行；传信纸船终端用户一律拒绝；其余需已开通 pm 应用服务。
     */
    public boolean canAccess() {
        if (LoginService.getCurrentUserId() == null) {
            return false;
        }
        if (isBizUser()) {
            return false;
        }
        if (LoginService.hasAuthority("ROLE_admin")) {
            return true;
        }
        Long sysUserId = LoginService.getCurrentSysUserId();
        return sysUserId != null && sysUserAppService.hasApp(sysUserId, "pm");
    }

    /** 校验当前登录已开通 pm 应用服务(超级管理员不受限) */
    public void requirePmApp() {
        if (isBizUser()) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前账号无权访问项目管理系统");
        }
        if (LoginService.hasAuthority("ROLE_admin")) {
            return;
        }
        Long sysUserId = LoginService.getCurrentSysUserId();
        if (sysUserId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (!sysUserAppService.hasApp(sysUserId, "pm")) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "未开通项目管理系统服务");
        }
    }

    /** 获取当前登录的pm用户；平台用户按 sys_user_id 映射，无对应pm资料时返回null；未登录抛401 */
    public PmUser currentPmUser() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        requirePmApp();
        if (isSysUser()) {
            Long sysUserId = LoginService.getCurrentSysUserId();
            if (sysUserId == null) {
                return null;
            }
            return pmUserDao.selectOneByQuery(QueryWrapper.create()
                    .and(new QueryColumn("sys_user_id").eq(sysUserId))
                    .and(new QueryColumn("sys005").eq(1)));
        }
        if (!"pm".equals(LoginService.getCurrentUserType())) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前账号无权访问项目管理系统");
        }
        PmUser user = pmUserDao.selectOneById(userId - PM_USER_ID_OFFSET);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    /**
     * 校验当前用户具备指定角色之一(平台用户直接放行，pm admin 始终放行)
     *
     * @param roles 允许的角色: owner/product/manager/dev/tester
     */
    public void requireRole(String... roles) {
        PmUser user = currentPmUser();
        if (user == null) {
            return;
        }
        if ("admin".equals(user.getRole())) {
            return;
        }
        for (String role : roles) {
            if (role.equals(user.getRole())) {
                return;
            }
        }
        throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前角色无权执行该操作");
    }

    /** 当前pm用户id(平台用户返回null) */
    public Long currentPmUserId() {
        PmUser user = currentPmUser();
        return user == null ? null : user.getId();
    }
}
