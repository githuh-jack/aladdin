package com.aladdin.system.edu.service;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.system.edu.auth.EduOffsets;
import com.aladdin.system.grade.dao.GsUserDao;
import com.aladdin.system.grade.entity.GsUser;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrUser;
import org.springframework.stereotype.Service;

/**
 * 教学域登录上下文：根据登录态 id 区间识别 gs/tr/平台用户
 *
 * @author cles
 * @date 2026/12/17
 */
@Service
public class EduContextService {

    private final GsUserDao gsUserDao;
    private final TrUserDao trUserDao;

    public EduContextService(GsUserDao gsUserDao, TrUserDao trUserDao) {
        this.gsUserDao = gsUserDao;
        this.trUserDao = trUserDao;
    }

    public Context resolve(String domainParam) {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        Context ctx = new Context();
        ctx.userId = userId;
        if (EduOffsets.isSysUser(userId)) {
            ctx.sysUser = true;
            ctx.admin = true;
            ctx.domain = (domainParam == null || domainParam.isEmpty()) ? "gs" : domainParam;
            ctx.role = "admin";
            ctx.realName = "系统管理员";
            return ctx;
        }
        if (EduOffsets.isGsUser(userId)) {
            GsUser user = gsUserDao.selectOneById(userId);
            if (user == null) {
                throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
            }
            ctx.domain = "gs";
            ctx.role = user.getRole();
            ctx.classId = user.getClassId();
            ctx.realName = user.getRealName();
            ctx.admin = "admin".equals(user.getRole());
            return ctx;
        }
        if (EduOffsets.isTrUser(userId)) {
            TrUser user = trUserDao.selectOneById(userId);
            if (user == null) {
                throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
            }
            ctx.domain = "tr";
            ctx.role = user.getRole();
            ctx.realName = user.getRealName();
            ctx.admin = "admin".equals(user.getRole());
            return ctx;
        }
        throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前登录不属于教学域");
    }

    public static class Context {
        public Long userId;
        public String domain = "";
        public String role = "student";
        public Long classId;
        public String realName = "";
        public boolean sysUser;
        public boolean admin;
    }
}
