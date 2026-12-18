package com.aladdin.system.train.controller;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.system.edu.auth.EduOffsets;
import com.aladdin.system.train.dao.TrClassDao;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrClass;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.aladdin.system.train.entity.table.TrClassTableDef.TR_CLASS;

/**
 * 培训系统-身份辅助
 * tr_user 与 sys_user/pm_user/gs_user 相互独立；平台系统用户视为管理员，
 * 其他域登录态一律拒绝，避免跨域越权。
 *
 * @author cles
 * @date 2026/12/15
 */
@Component
public class TrAuthHelper {

    private final TrUserDao trUserDao;
    private final TrClassDao trClassDao;

    public TrAuthHelper(TrUserDao trUserDao, TrClassDao trClassDao) {
        this.trUserDao = trUserDao;
        this.trClassDao = trClassDao;
    }

    public boolean isSysUser() {
        return EduOffsets.isSysUser(LoginService.getCurrentUserId());
    }

    public TrUser currentUser() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (EduOffsets.isSysUser(userId)) {
            return null;
        }
        if (!EduOffsets.isTrUser(userId)) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前登录不属于培训系统");
        }
        TrUser user = trUserDao.selectOneById(userId);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    public Long currentUserId() {
        TrUser user = currentUser();
        return user == null ? null : user.getId();
    }

    public String currentRole() {
        TrUser user = currentUser();
        return user == null ? "admin" : user.getRole();
    }

    public void requireRole(String... roles) {
        if (isSysUser()) {
            return;
        }
        TrUser user = currentUser();
        if (user == null || "admin".equals(user.getRole())) {
            return;
        }
        for (String role : roles) {
            if (role.equals(user.getRole())) {
                return;
            }
        }
        throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前角色无权执行该操作");
    }

    /** 校验当前登录属于培训系统(平台用户放行，跨域登录拒绝) */
    public void requireLogin() {
        currentUser();
    }

    public boolean isAdmin() {
        if (isSysUser()) {
            return true;
        }
        TrUser user = currentUser();
        return user != null && "admin".equals(user.getRole());
    }

    /** 老师仅可操作自己任课的班级；财务/管理员不限制 */
    public boolean canAccessClass(Long classId) {
        if (isAdmin()) {
            return true;
        }
        TrUser user = currentUser();
        if (user == null) {
            return false;
        }
        if ("finance".equals(user.getRole())) {
            return true;
        }
        if (!"teacher".equals(user.getRole()) || classId == null) {
            return false;
        }
        TrClass clazz = trClassDao.selectOneById(classId);
        return clazz != null && user.getId().equals(clazz.getTeacherId());
    }

    public void requireClassAccess(Long classId) {
        if (!canAccessClass(classId)) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "无权操作该班级数据");
        }
    }

    /** 老师可见班级id；管理员/财务返回 null 表示不限制 */
    public List<Long> accessibleClassIds() {
        if (isAdmin()) {
            return null;
        }
        TrUser user = currentUser();
        if (user == null) {
            return List.of();
        }
        if ("finance".equals(user.getRole())) {
            return null;
        }
        if (!"teacher".equals(user.getRole())) {
            return List.of();
        }
        return trClassDao.selectListByQuery(QueryWrapper.create()
                        .select(TR_CLASS.ID)
                        .where(TR_CLASS.TEACHER_ID.eq(user.getId())))
                .stream().map(TrClass::getId).collect(java.util.stream.Collectors.toList());
    }
}
