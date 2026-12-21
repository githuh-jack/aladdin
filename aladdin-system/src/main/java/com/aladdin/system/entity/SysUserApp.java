package com.aladdin.system.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 用户应用服务授权(sys_user_app)
 * 账号统一到sys_user，后台用户开通某个应用服务后才能查看/进入对应应用
 *
 * @author cles
 * @date 2026/11/29
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("sys_user_app")
public class SysUserApp extends BaseEntity {

    /** sys_user.id */
    private Long userId;
    /** 应用编码(sys_app.app_code) */
    private String appCode;
    /** 状态 1开通 0关闭 */
    private Integer status;
}
