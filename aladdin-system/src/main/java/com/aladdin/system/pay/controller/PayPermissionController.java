package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.system.pay.dao.PayPermissionDao;
import com.aladdin.system.pay.entity.PayPermission;
import com.aladdin.system.pay.service.PayAuthHelper;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 统一收费中心-收款权限(单独授权账号)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/permission")
public class PayPermissionController {

    private final PayPermissionDao permissionDao;
    private final TrUserDao trUserDao;
    private final PayAuthHelper auth;

    public PayPermissionController(PayPermissionDao permissionDao, TrUserDao trUserDao, PayAuthHelper auth) {
        this.permissionDao = permissionDao;
        this.trUserDao = trUserDao;
        this.auth = auth;
    }

    @GetMapping("/options")
    public R<List<Map<String, String>>> options() {
        auth.require(PayAuthHelper.PERMISSION_MANAGE);
        List<Map<String, String>> list = new ArrayList<>();
        for (String[] option : PayAuthHelper.PERMISSION_OPTIONS) {
            Map<String, String> item = new LinkedHashMap<>();
            item.put("value", option[0]);
            item.put("label", option[1]);
            list.add(item);
        }
        return R.ok(list);
    }

    /** 培训账号及其已授收款权限 */
    @GetMapping("/users")
    public R<List<Map<String, Object>>> users(@RequestParam(required = false) String keyword) {
        auth.require(PayAuthHelper.PERMISSION_MANAGE);
        QueryWrapper wrapper = QueryWrapper.create()
                .where(new QueryColumn("status").eq(1));
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(new QueryColumn("real_name").like(keyword)
                    .or(new QueryColumn("username").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("id"), true).limit(200);
        List<TrUser> users = trUserDao.selectListByQuery(wrapper);
        List<Long> ids = users.stream().map(TrUser::getId).collect(Collectors.toList());
        Map<Long, List<String>> grants = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            permissionDao.selectListByQuery(QueryWrapper.create()
                            .where(new QueryColumn("user_id").in(ids))
                            .and(new QueryColumn("status").eq(1)))
                    .forEach(p -> grants.computeIfAbsent(p.getUserId(), k -> new ArrayList<>())
                            .add(p.getPermission()));
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (TrUser user : users) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("userId", user.getId());
            item.put("username", user.getUsername());
            item.put("realName", user.getRealName());
            item.put("role", user.getRole());
            item.put("permissions", grants.getOrDefault(user.getId(), List.of()));
            list.add(item);
        }
        return R.ok(list);
    }

    /** 覆盖式授权：传入权限编码集合，空集合表示回收 */
    @PostMapping("/grant")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> grant(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.PERMISSION_MANAGE);
        Long userId = body.get("userId") == null ? null : Long.valueOf(String.valueOf(body.get("userId")));
        if (userId == null) {
            return R.fail("请选择账号");
        }
        TrUser user = trUserDao.selectOneById(userId);
        if (user == null) {
            return R.fail("账号不存在");
        }
        List<String> allowed = PayAuthHelper.PERMISSION_OPTIONS.stream()
                .map(o -> o[0]).collect(Collectors.toList());
        List<String> permissions = new ArrayList<>();
        Object raw = body.get("permissions");
        if (raw instanceof List) {
            for (Object item : (List<?>) raw) {
                String value = String.valueOf(item);
                if (allowed.contains(value)) {
                    permissions.add(value);
                }
            }
        }
        // 逻辑删除模式下不能物理重插，按已有记录启用/停用
        List<PayPermission> exists = permissionDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId)));
        Map<String, PayPermission> existsMap = new LinkedHashMap<>();
        exists.forEach(item -> existsMap.put(item.getPermission(), item));
        PayAuthHelper.PayUser operator = auth.current();
        for (PayPermission item : exists) {
            boolean keep = permissions.contains(item.getPermission());
            int targetStatus = keep ? 1 : 0;
            if (item.getStatus() == null || item.getStatus() != targetStatus) {
                item.setStatus(targetStatus);
                item.setGrantBy(operator.id);
                item.setGrantName(operator.name);
                permissionDao.update(item);
            }
        }
        for (String permission : permissions) {
            if (existsMap.containsKey(permission)) {
                continue;
            }
            PayPermission item = new PayPermission();
            item.setUserId(userId);
            item.setUserDomain("tr");
            item.setPermission(permission);
            item.setStatus(1);
            item.setGrantBy(operator.id);
            item.setGrantName(operator.name);
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            permissionDao.insert(item);
        }
        return R.ok();
    }

    /** 当前登录的收费中心权限(前端按钮/菜单控制) */
    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        PayAuthHelper.PayUser user = auth.current();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", user.id);
        data.put("name", user.name);
        data.put("role", user.role);
        data.put("sysUser", user.sysUser);
        data.put("admin", user.admin);
        data.put("finance", user.finance);
        data.put("permissions", auth.permissions());
        return R.ok(data);
    }
}
