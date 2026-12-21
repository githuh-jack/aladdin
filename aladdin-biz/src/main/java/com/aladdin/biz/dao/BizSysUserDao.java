package com.aladdin.biz.dao;

import com.aladdin.biz.entity.BizSysUser;
import com.aladdin.common.db.base.BaseDao;
import com.mybatisflex.core.query.QueryWrapper;

/**
 * 统一账号(sys_user)DAO
 *
 * @author cles
 * @date 2026/11/29
 */
public interface BizSysUserDao extends BaseDao<BizSysUser> {

    default BizSysUser selectByUsername(String username) {
        return selectOneByQuery(QueryWrapper.create()
                .from("sys_user")
                .where("username = ?", username)
                .and("sys005 = 1")
                .limit(1));
    }
}
