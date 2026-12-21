package com.aladdin.system.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.entity.SysUserApp;
import com.mybatisflex.core.query.QueryWrapper;

import java.util.List;

/**
 * 用户应用服务授权DAO
 *
 * @author cles
 * @date 2026/11/29
 */
public interface SysUserAppDao extends BaseDao<SysUserApp> {

    /** 查询用户开通的应用编码(字符串from不会自动附加逻辑删除，显式过滤) */
    default List<String> selectAppCodes(Long userId) {
        return selectListByQueryAs(QueryWrapper.create()
                .select("app_code")
                .from("sys_user_app")
                .where("user_id = ?", userId)
                .and("status = 1")
                .and("sys005 = 1"), String.class);
    }

    /** 查询用户全部授权记录(含关闭/逻辑删除状态，用于覆盖式授权) */
    default List<SysUserApp> selectAllByUserId(Long userId) {
        return selectListByQuery(QueryWrapper.create()
                .from("sys_user_app")
                .where("user_id = ?", userId));
    }
}
