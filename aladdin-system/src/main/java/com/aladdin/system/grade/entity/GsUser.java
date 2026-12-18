package com.aladdin.system.grade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 成绩系统-用户(独立于sys_user/pm_user，由系统内维护)
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("gs_user")
public class GsUser extends BaseEntity {

    private String username;
    private String password;
    private String realName;
    /** 角色: admin管理员 / teacher老师 / student学生 */
    private String role;
    /** 学生所属班级 */
    private Long classId;
    private String phone;
    /** 1正常 0禁用 */
    private Integer status;

    @Column(ignore = true)
    private String className;
}
