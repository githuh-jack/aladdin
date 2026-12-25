package com.aladdin.system.pay.service;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.system.dao.SysUserDao;
import com.aladdin.system.edu.auth.EduOffsets;
import com.aladdin.system.entity.SysUser;
import com.aladdin.system.pay.dao.PayPermissionDao;
import com.aladdin.system.pay.entity.PayPermission;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 统一收费中心-权限校验
 * 平台管理员/培训管理员默认全部权限，培训财务默认业务权限，
 * 其他账号必须通过 pay_permission 单独授权，才能录入/确认/退款/记账。
 *
 * @author cles
 * @date 2026/12/17
 */
@Component
public class PayAuthHelper {

    public static final String ORDER_VIEW = "order:view";
    public static final String ORDER_CREATE = "order:create";
    public static final String ORDER_CONFIRM = "order:confirm";
    public static final String ORDER_REFUND = "order:refund";
    public static final String EXPENSE_VIEW = "expense:view";
    public static final String EXPENSE_EDIT = "expense:edit";
    public static final String REPORT_VIEW = "report:view";
    public static final String RECON_VIEW = "recon:view";
    public static final String RECON_MANAGE = "recon:manage";
    public static final String CONFIG_MANAGE = "config:manage";
    public static final String PERMISSION_MANAGE = "permission:manage";

    /** 权限点定义(编码 -> 名称) */
    public static final List<String[]> PERMISSION_OPTIONS = List.of(
            new String[]{ORDER_VIEW, "查看订单"},
            new String[]{ORDER_CREATE, "新增/代录订单"},
            new String[]{ORDER_CONFIRM, "确认收款"},
            new String[]{ORDER_REFUND, "订单退款"},
            new String[]{EXPENSE_VIEW, "查看支出"},
            new String[]{EXPENSE_EDIT, "录入支出"},
            new String[]{REPORT_VIEW, "查看财务报表"},
            new String[]{RECON_VIEW, "查看退款对账"},
            new String[]{RECON_MANAGE, "退款对账管理"},
            new String[]{CONFIG_MANAGE, "支付配置"},
            new String[]{PERMISSION_MANAGE, "收款权限管理"});

    private final TrUserDao trUserDao;
    private final SysUserDao sysUserDao;
    private final PayPermissionDao permissionDao;

    public PayAuthHelper(TrUserDao trUserDao, SysUserDao sysUserDao, PayPermissionDao permissionDao) {
        this.trUserDao = trUserDao;
        this.sysUserDao = sysUserDao;
        this.permissionDao = permissionDao;
    }

    public PayUser current() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        PayUser user = new PayUser();
        user.id = userId;
        if (EduOffsets.isSysUser()) {
            user.sysUser = true;
            user.admin = true;
            user.domain = "sys";
            user.role = "admin";
            SysUser sysUser = sysUserDao.selectOneById(userId);
            user.name = sysUser == null || sysUser.getRealName() == null ? "系统管理员" : sysUser.getRealName();
            return user;
        }
        if (EduOffsets.isTrUser()) {
            TrUser trUser = trUserDao.selectOneById(userId);
            if (trUser == null) {
                throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
            }
            user.domain = "tr";
            user.role = trUser.getRole();
            user.name = trUser.getRealName();
            user.admin = "admin".equals(trUser.getRole());
            user.finance = "finance".equals(trUser.getRole());
            return user;
        }
        throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "当前登录无收费中心权限");
    }

    /** 培训学员/其他普通用户：仅可使用"我的付款"自助功能 */
    public PayUser currentTrUser() {
        PayUser user = current();
        if (!"tr".equals(user.domain) || user.admin || user.finance) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "仅培训账号可使用我的付款");
        }
        return user;
    }

    public boolean has(String permission) {
        PayUser user = current();
        if (user.sysUser || user.admin) {
            return true;
        }
        if (user.finance) {
            return !CONFIG_MANAGE.equals(permission) && !PERMISSION_MANAGE.equals(permission);
        }
        Set<String> granted = grantedPermissions(user.id);
        if (granted.contains(permission)) {
            return true;
        }
        // 业务操作权限隐含查看权限
        if (ORDER_VIEW.equals(permission)) {
            return granted.contains(ORDER_CREATE) || granted.contains(ORDER_CONFIRM)
                    || granted.contains(ORDER_REFUND);
        }
        if (EXPENSE_VIEW.equals(permission)) {
            return granted.contains(EXPENSE_EDIT);
        }
        if (RECON_VIEW.equals(permission)) {
            return granted.contains(RECON_MANAGE);
        }
        return false;
    }

    public void require(String permission) {
        if (!has(permission)) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "无收费中心操作权限:" + permission);
        }
    }

    /** 当前登录的有效权限集合 */
    public Set<String> permissions() {
        PayUser user = current();
        Set<String> result = new LinkedHashSet<>();
        if (user.sysUser || user.admin) {
            for (String[] option : PERMISSION_OPTIONS) {
                result.add(option[0]);
            }
            return result;
        }
        if (user.finance) {
            for (String[] option : PERMISSION_OPTIONS) {
                if (!CONFIG_MANAGE.equals(option[0]) && !PERMISSION_MANAGE.equals(option[0])) {
                    result.add(option[0]);
                }
            }
            return result;
        }
        result.addAll(grantedPermissions(user.id));
        return result;
    }

    /** 是否拥有收费中心任一管理权限(用于菜单展示) */
    public boolean hasAnyPermission() {
        return !permissions().isEmpty();
    }

    private Set<String> grantedPermissions(Long userId) {
        List<PayPermission> list = permissionDao.selectListByQuery(QueryWrapper.create()
                .where(new com.mybatisflex.core.query.QueryColumn("user_id").eq(userId))
                .and(new com.mybatisflex.core.query.QueryColumn("status").eq(1)));
        Set<String> result = new LinkedHashSet<>();
        list.forEach(p -> result.add(p.getPermission()));
        return result;
    }

    public static class PayUser {
        public Long id;
        public String domain = "";
        public String role = "";
        public String name = "";
        public boolean sysUser;
        public boolean admin;
        public boolean finance;
    }
}
