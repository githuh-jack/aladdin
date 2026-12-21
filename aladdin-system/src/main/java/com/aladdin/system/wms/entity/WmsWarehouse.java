package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 仓储管理系统-仓库
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_warehouse")
public class WmsWarehouse extends BaseEntity {

    private String code;
    private String name;
    private String address;
    private String manager;
    private String phone;
    /** 0停用 1启用 */
    private Integer status;
    private String remark;
}
