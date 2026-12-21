package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 仓储管理系统-物料
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_item")
public class WmsItem extends BaseEntity {

    private String sku;
    private String name;
    private String category;
    private String spec;
    private String unit;
    private String barcode;
    /** 是否批次管理 0否1是 */
    private Integer batchFlag;
    /** 是否效期管理 0否1是 */
    private Integer expiryFlag;
    private BigDecimal safetyStock;
    private BigDecimal maxStock;
    private BigDecimal costPrice;
    private Integer status;
    private String remark;
}
