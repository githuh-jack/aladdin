package com.aladdin.biz.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 统一账号(sys_user)最小实体
 * 传信纸船注册/登录统一读写 sys_user，biz_user 仅保留业务资料
 *
 * @author cles
 * @date 2026/11/29
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("sys_user")
public class BizSysUser extends BaseEntity {

    private String username;
    private String password;
    private String nickname;
    private String realName;
    private String email;
    private String phone;
    private String inviteCode;
    private Integer status;
}
