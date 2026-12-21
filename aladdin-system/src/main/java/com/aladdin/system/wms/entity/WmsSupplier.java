package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 仓储管理系统-供应商
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_supplier")
public class WmsSupplier extends BaseEntity {

    private String code;
    private String name;
    private String contact;
    private String phone;
    private String address;
    private Integer status;
    private String remark;
}
