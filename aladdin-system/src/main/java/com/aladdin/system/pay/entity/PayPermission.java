package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 统一收费中心-单独授权的收款权限
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_permission")
public class PayPermission extends BaseEntity {

    private Long userId;
    private String userDomain;
    private String permission;
    private Integer status;
    private Long grantBy;
    private String grantName;
}
