package com.aladdin.system.service;

import com.aladdin.common.db.base.BaseService;
import com.aladdin.system.entity.SysUserApp;

import java.util.List;
import java.util.Set;

/**
 * 用户应用服务授权服务
 *
 * @author cles
 * @date 2026/11/29
 */
public interface SysUserAppService extends BaseService<SysUserApp> {

    /** 用户已开通的应用编码 */
    Set<String> getAppCodes(Long userId);

    /** 是否已开通指定应用 */
    boolean hasApp(Long userId, String appCode);

    /** 开通应用(幂等，含历史逻辑删除行恢复) */
    void grant(Long userId, String appCode);

    /** 关闭应用 */
    void revoke(Long userId, String appCode);

    /** 覆盖式设置用户应用(空列表表示全部关闭) */
    void replace(Long userId, List<String> appCodes);
}
