package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 培训系统-用户(独立于sys_user/pm_user/gs_user)
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_user")
public class TrUser extends BaseEntity {

    private String username;
    private String password;
    private String realName;
    /** 角色: admin管理员 / teacher老师 / finance财务 / student学员 */
    private String role;
    private String phone;
    /** 1正常 0禁用 */
    private Integer status;
}
