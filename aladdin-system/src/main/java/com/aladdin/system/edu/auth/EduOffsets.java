package com.aladdin.system.edu.auth;

/**
 * 教学域登录态id空间约定
 * sys_user:      &lt; 200000
 * pm_user:       200000 ~ 499999 (pm 登录态为 200000 + pm_user.id)
 * gs_user:       500000 ~ 599999
 * tr_user:       600000 ~
 *
 * @author cles
 * @date 2026/12/15
 */
public final class EduOffsets {

    /** 成绩系统用户起始id */
    public static final long GS_USER_BASE = 500_000L;
    /** 培训系统用户起始id */
    public static final long TR_USER_BASE = 600_000L;
    /** 平台系统用户(sys_user)上限 */
    public static final long SYS_USER_LIMIT = 200_000L;

    private EduOffsets() {
    }

    public static boolean isGsUser(Long userId) {
        return userId != null && userId >= GS_USER_BASE && userId < TR_USER_BASE;
    }

    public static boolean isTrUser(Long userId) {
        return userId != null && userId >= TR_USER_BASE;
    }

    /** 平台系统管理员(sys_user) */
    public static boolean isSysUser(Long userId) {
        return userId != null && userId < SYS_USER_LIMIT;
    }

    /** gs/tr/"" */
    public static String domainOf(Long userId) {
        if (isGsUser(userId)) {
            return "gs";
        }
        if (isTrUser(userId)) {
            return "tr";
        }
        return "";
    }
}
