package com.aladdin.system.grade.controller;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.system.edu.auth.EduOffsets;
import com.aladdin.system.grade.dao.GsClassDao;
import com.aladdin.system.grade.dao.GsClassTeacherDao;
import com.aladdin.system.grade.dao.GsUserDao;
import com.aladdin.system.grade.entity.GsClass;
import com.aladdin.system.grade.entity.GsUser;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

import static com.aladdin.system.grade.entity.table.GsClassTableDef.GS_CLASS;
import static com.aladdin.system.grade.entity.table.GsClassTeacherTableDef.GS_CLASS_TEACHER;

/**
 * 成绩系统-身份辅助
 * gs_user 与 sys_user/pm_user/tr_user 相互独立；平台系统用户视为管理员，
 * 其他域(pm/tr)登录态一律拒绝，避免跨域越权。
 *
 * @author cles
 * @date 2026/12/15
 */
@Component
public class GsAuthHelper {

    private final GsUserDao gsUserDao;
    private final GsClassDao gsClassDao;
    private final GsClassTeacherDao gsClassTeacherDao;

    public GsAuthHelper(GsUserDao gsUserDao, GsClassDao gsClassDao, GsClassTeacherDao gsClassTeacherDao) {
        this.gsUserDao = gsUserDao;
        this.gsClassDao = gsClassDao;
        this.gsClassTeacherDao = gsClassTeacherDao;
    }

    public boolean isSysUser() {
        return EduOffsets.isSysUser(LoginService.getCurrentUserId());
    }

    /** 当前登录的gs用户；平台用户返回null；未登录/跨域抛异常 */
    public GsUser currentUser() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        if (EduOffsets.isSysUser(userId)) {
            return null;
        }
        if (!EduOffsets.isGsUser(userId)) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前登录不属于成绩系统");
        }
        GsUser user = gsUserDao.selectOneById(userId);
        if (user == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    public Long currentUserId() {
        GsUser user = currentUser();
        return user == null ? null : user.getId();
    }

    public String currentRole() {
        GsUser user = currentUser();
        return user == null ? "admin" : user.getRole();
    }

    /** 校验当前用户具备指定角色之一(平台用户直接放行，gs admin 始终放行) */
    public void requireRole(String... roles) {
        if (isSysUser()) {
            return;
        }
        GsUser user = currentUser();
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

    /** 仅管理员 */
    public void requireAdmin() {
        requireRole("admin");
    }

    /** 校验当前登录属于成绩系统(平台用户放行，跨域登录拒绝) */
    public void requireLogin() {
        currentUser();
    }

    public boolean isAdmin() {
        if (isSysUser()) {
            return true;
        }
        GsUser user = currentUser();
        return user != null && "admin".equals(user.getRole());
    }

    /** 老师是否可操作指定班级(班主任或任课老师) */
    public boolean canAccessClass(Long classId) {
        if (isAdmin()) {
            return true;
        }
        GsUser user = currentUser();
        if (user == null || !"teacher".equals(user.getRole()) || classId == null) {
            return false;
        }
        GsClass clazz = gsClassDao.selectOneById(classId);
        if (clazz != null && user.getId().equals(clazz.getHeadTeacherId())) {
            return true;
        }
        Long count = gsClassTeacherDao.selectCountByQuery(QueryWrapper.create()
                .where(GS_CLASS_TEACHER.CLASS_ID.eq(classId))
                .and(GS_CLASS_TEACHER.TEACHER_ID.eq(user.getId())));
        return count != null && count > 0;
    }

    public void requireClassAccess(Long classId) {
        if (!canAccessClass(classId)) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "无权操作该班级数据");
        }
    }

    /** 老师可见班级id；管理员返回 null 表示不限制 */
    public List<Long> accessibleClassIds() {
        if (isAdmin()) {
            return null;
        }
        GsUser user = currentUser();
        if (user == null || !"teacher".equals(user.getRole())) {
            return List.of();
        }
        List<Long> ids = new ArrayList<>();
        List<GsClass> headClasses = gsClassDao.selectListByQuery(QueryWrapper.create()
                .select(GS_CLASS.ID)
                .where(GS_CLASS.HEAD_TEACHER_ID.eq(user.getId())));
        headClasses.forEach(c -> ids.add(c.getId()));
        gsClassTeacherDao.selectListByQuery(QueryWrapper.create()
                        .where(GS_CLASS_TEACHER.TEACHER_ID.eq(user.getId())))
                .forEach(rel -> {
                    if (!ids.contains(rel.getClassId())) {
                        ids.add(rel.getClassId());
                    }
                });
        return ids;
    }
}
