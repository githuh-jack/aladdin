package com.aladdin.system.edu.auth;

import com.aladdin.common.security.service.LoginService;

/**
 * 教学域身份判定
 * <p>
 * 身份一律取自签名 Token 中的 userType 声明(sys/gs/tr/biz/pm)，禁止再用用户ID区间推断。
 * 原因：各业务表自增ID区间并不互斥(biz_user 自增起点为 10000，落在 sys_user 区间内)，
 * 按"id &lt; 200000 即系统用户"判断会把公开注册的传信纸船用户当成平台管理员。
 *
 * @author cles
 * @date 2026/12/15
 */
public final class EduOffsets {

    /** 平台系统用户(sys_user) */
    public static final String USER_TYPE_SYS = "sys";

    /** 成绩系统用户(gs_user) */
    public static final String USER_TYPE_GS = "gs";

    /** 培训系统用户(tr_user) */
    public static final String USER_TYPE_TR = "tr";

    /** gs_user 表自增起点，仅用于菜单分区判断，不参与鉴权 */
    public static final long GS_USER_BASE = 500_000L;

    private EduOffsets() {
    }

    /** 当前登录用户类型，未登录或Token未携带声明时返回空串 */
    public static String currentUserType() {
        String userType = LoginService.getCurrentUserType();
        return userType == null ? "" : userType;
    }

    /** 当前登录是否为平台系统用户 */
    public static boolean isSysUser() {
        return USER_TYPE_SYS.equals(currentUserType());
    }

    /** 当前登录是否为成绩系统用户 */
    public static boolean isGsUser() {
        return USER_TYPE_GS.equals(currentUserType());
    }

    /** 当前登录是否为培训系统用户 */
    public static boolean isTrUser() {
        return USER_TYPE_TR.equals(currentUserType());
    }
}
