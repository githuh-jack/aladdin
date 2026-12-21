package com.aladdin.system.service.impl;

import com.aladdin.common.db.base.BaseServiceImpl;
import com.aladdin.system.dao.SysUserAppDao;
import com.aladdin.system.entity.SysUserApp;
import com.aladdin.system.service.SysUserAppService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户应用服务授权实现
 * 授权行不做物理删除：关闭时 status=0，重新开通时通过唯一键冲突更新恢复
 *
 * @author cles
 * @date 2026/11/29
 */
@Service
public class SysUserAppServiceImpl extends BaseServiceImpl<SysUserAppDao, SysUserApp> implements SysUserAppService {

    private final JdbcTemplate jdbcTemplate;

    public SysUserAppServiceImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public Set<String> getAppCodes(Long userId) {
        if (userId == null) {
            return new HashSet<>();
        }
        return new HashSet<>(getMapper().selectAppCodes(userId));
    }

    @Override
    public boolean hasApp(Long userId, String appCode) {
        if (userId == null || appCode == null || appCode.isEmpty()) {
            return false;
        }
        return getAppCodes(userId).contains(appCode);
    }

    @Override
    public void grant(Long userId, String appCode) {
        if (userId == null || appCode == null || appCode.trim().isEmpty()) {
            return;
        }
        jdbcTemplate.update("INSERT INTO sys_user_app (user_id, app_code, status, sys001, sys005) " +
                        "VALUES (?, ?, 1, NOW(), 1) " +
                        "ON DUPLICATE KEY UPDATE status = 1, sys005 = 1, sys002 = NOW()",
                userId, appCode.trim());
    }

    @Override
    public void revoke(Long userId, String appCode) {
        if (userId == null || appCode == null || appCode.trim().isEmpty()) {
            return;
        }
        jdbcTemplate.update("UPDATE sys_user_app SET status = 0, sys002 = NOW() " +
                "WHERE user_id = ? AND app_code = ?", userId, appCode.trim());
    }

    @Override
    public void replace(Long userId, List<String> appCodes) {
        if (userId == null) {
            return;
        }
        Set<String> target = new HashSet<>();
        if (appCodes != null) {
            for (String code : appCodes) {
                if (code != null && !code.trim().isEmpty()) {
                    target.add(code.trim());
                }
            }
        }
        // 关闭未包含的应用
        for (SysUserApp exist : getMapper().selectAllByUserId(userId)) {
            if (!target.contains(exist.getAppCode())) {
                revoke(userId, exist.getAppCode());
            }
        }
        for (String code : target) {
            grant(userId, code);
        }
    }
}
