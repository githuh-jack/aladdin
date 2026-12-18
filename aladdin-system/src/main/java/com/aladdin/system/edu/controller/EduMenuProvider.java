package com.aladdin.system.edu.controller;

import com.aladdin.system.dao.SysResourceDao;
import com.aladdin.system.edu.auth.EduOffsets;
import com.aladdin.system.entity.SysResource;
import com.aladdin.system.grade.dao.GsUserDao;
import com.aladdin.system.grade.entity.GsUser;
import com.aladdin.system.pay.dao.PayPermissionDao;
import com.aladdin.system.pay.entity.PayPermission;
import com.aladdin.system.pay.service.PayAuthHelper;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 教学域-菜单提供者
 * /menu/all 识别 gs/tr 登录态时，按各域角色返回对应菜单子集
 *
 * @author cles
 * @date 2026/12/15
 */
@Component
public class EduMenuProvider {

    public static final String GS_MENU_ROOT_PATH = "/app/gs";
    public static final String TR_MENU_ROOT_PATH = "/app/tr";
    public static final String PAY_MENU_ROOT_PATH = "/app/pay";

    /** 收费中心菜单路径 */
    private static final String PAY_MENU_ORDER = "/app/pay/order";
    private static final String PAY_MENU_EXPENSE = "/app/pay/expense";
    private static final String PAY_MENU_REPORT = "/app/pay/report";
    private static final String PAY_MENU_CONFIG = "/app/pay/config";
    private static final String PAY_MENU_PERMISSION = "/app/pay/permission";

    /** 成绩系统角色 -> 可见子菜单 */
    private static final Map<String, Set<String>> GS_ROLE_MENUS = Map.of(
            "teacher", Set.of("/app/gs/class", "/app/gs/exam", "/app/gs/score", "/app/gs/message",
                    "/app/gs/analysis", "/app/gs/account"),
            "student", Set.of("/app/gs/query", "/app/gs/message", "/app/gs/account"));

    /** 培训系统角色 -> 可见子菜单 */
    private static final Map<String, Set<String>> TR_ROLE_MENUS = Map.of(
            "teacher", Set.of("/app/tr/course", "/app/tr/class", "/app/tr/lesson", "/app/tr/message",
                    "/app/tr/account"),
            "finance", Set.of("/app/tr/class", "/app/tr/enroll", "/app/tr/order", "/app/tr/message",
                    "/app/tr/report", "/app/tr/account"),
            "student", Set.of("/app/tr/my", "/app/tr/pay", "/app/tr/message", "/app/tr/account"));

    private final SysResourceDao sysResourceDao;
    private final GsUserDao gsUserDao;
    private final TrUserDao trUserDao;
    private final PayPermissionDao payPermissionDao;

    public EduMenuProvider(SysResourceDao sysResourceDao, GsUserDao gsUserDao, TrUserDao trUserDao,
                           PayPermissionDao payPermissionDao) {
        this.sysResourceDao = sysResourceDao;
        this.gsUserDao = gsUserDao;
        this.trUserDao = trUserDao;
        this.payPermissionDao = payPermissionDao;
    }

    public static boolean isEduUser(Long userId) {
        return EduOffsets.isGsUser(userId) || EduOffsets.isTrUser(userId);
    }

    public List<Map<String, Object>> getRoutes(Long loginId) {
        if (EduOffsets.isGsUser(loginId)) {
            GsUser user = gsUserDao.selectOneById(loginId);
            if (user == null) {
                return List.of();
            }
            String role = user.getRole() == null ? "admin" : user.getRole();
            return buildRoutes(GS_MENU_ROOT_PATH, role, GS_ROLE_MENUS, "EduGs");
        }
        if (EduOffsets.isTrUser(loginId)) {
            TrUser user = trUserDao.selectOneById(loginId);
            if (user == null) {
                return List.of();
            }
            String role = user.getRole() == null ? "admin" : user.getRole();
            List<Map<String, Object>> routes = new ArrayList<>(
                    buildRoutes(TR_MENU_ROOT_PATH, role, TR_ROLE_MENUS, "EduTr"));
            routes.addAll(buildPayRoutes(user));
            return routes;
        }
        return List.of();
    }

    /** 培训管理员/财务/被授权账号可进入收费中心，学员仅保留"我的付款" */
    private List<Map<String, Object>> buildPayRoutes(TrUser user) {
        String role = user.getRole() == null ? "admin" : user.getRole();
        if ("admin".equals(role)) {
            return buildFilteredRoutes(PAY_MENU_ROOT_PATH, null, "EduPay");
        }
        Set<String> allowed = new LinkedHashSet<>();
        if ("finance".equals(role)) {
            allowed.add(PAY_MENU_ORDER);
            allowed.add(PAY_MENU_EXPENSE);
            allowed.add(PAY_MENU_REPORT);
            return buildFilteredRoutes(PAY_MENU_ROOT_PATH, allowed, "EduPay");
        }
        List<PayPermission> grants = payPermissionDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(user.getId()))
                .and(new QueryColumn("status").eq(1)));
        for (PayPermission grant : grants) {
            switch (grant.getPermission()) {
                case PayAuthHelper.ORDER_VIEW:
                case PayAuthHelper.ORDER_CREATE:
                case PayAuthHelper.ORDER_CONFIRM:
                case PayAuthHelper.ORDER_REFUND:
                    allowed.add(PAY_MENU_ORDER);
                    break;
                case PayAuthHelper.EXPENSE_VIEW:
                case PayAuthHelper.EXPENSE_EDIT:
                    allowed.add(PAY_MENU_EXPENSE);
                    break;
                case PayAuthHelper.REPORT_VIEW:
                    allowed.add(PAY_MENU_REPORT);
                    break;
                case PayAuthHelper.CONFIG_MANAGE:
                    allowed.add(PAY_MENU_CONFIG);
                    break;
                case PayAuthHelper.PERMISSION_MANAGE:
                    allowed.add(PAY_MENU_PERMISSION);
                    break;
                default:
                    break;
            }
        }
        if (allowed.isEmpty()) {
            return List.of();
        }
        return buildFilteredRoutes(PAY_MENU_ROOT_PATH, allowed, "EduPay");
    }

    private List<Map<String, Object>> buildRoutes(String rootPath, String role,
                                                  Map<String, Set<String>> roleMenus, String namePrefix) {
        Set<String> allowed = "admin".equals(role) ? null : roleMenus.getOrDefault(role, Collections.emptySet());
        return buildFilteredRoutes(rootPath, allowed, namePrefix);
    }

    /** allowed 为 null 表示全部可见 */
    private List<Map<String, Object>> buildFilteredRoutes(String rootPath, Set<String> allowed, String namePrefix) {
        List<SysResource> all = sysResourceDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("path").likeLeft(rootPath))
                .and(new QueryColumn("resource_type").eq("M"))
                .and(new QueryColumn("status").eq(1)));
        if (all.isEmpty()) {
            return List.of();
        }
        SysResource root = all.stream()
                .filter(r -> rootPath.equals(r.getPath()))
                .findFirst().orElse(null);
        List<SysResource> children = all.stream()
                .filter(r -> !rootPath.equals(r.getPath()))
                .sorted(Comparator.comparing(r -> r.getSort() == null ? 0 : r.getSort()))
                .collect(java.util.stream.Collectors.toList());
        if (allowed != null) {
            children.removeIf(r -> !allowed.contains(r.getPath()));
        }
        if (children.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> childRoutes = new ArrayList<>();
        for (SysResource child : children) {
            Map<String, Object> route = new LinkedHashMap<>();
            route.put("name", namePrefix + child.getId());
            route.put("path", child.getPath());
            Map<String, Object> meta = new LinkedHashMap<>();
            meta.put("title", child.getResourceName());
            if (child.getIcon() != null && !child.getIcon().isEmpty()) {
                meta.put("icon", child.getIcon());
            }
            if (child.getSort() != null) {
                meta.put("order", child.getSort());
            }
            route.put("meta", meta);
            route.put("component", child.getComponent() == null ? "" : child.getComponent());
            childRoutes.add(route);
        }
        if (root == null) {
            return childRoutes;
        }
        Map<String, Object> rootRoute = new LinkedHashMap<>();
        rootRoute.put("name", namePrefix + "Root");
        rootRoute.put("path", root.getPath());
        Map<String, Object> rootMeta = new LinkedHashMap<>();
        rootMeta.put("title", root.getResourceName());
        if (root.getIcon() != null && !root.getIcon().isEmpty()) {
            rootMeta.put("icon", root.getIcon());
        }
        rootMeta.put("order", root.getSort());
        rootRoute.put("meta", rootMeta);
        rootRoute.put("component", "BasicLayout");
        rootRoute.put("children", childRoutes);
        return List.of(rootRoute);
    }
}
