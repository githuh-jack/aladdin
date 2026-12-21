package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 仓储管理系统-盘点明细
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_stocktake_item")
public class WmsStocktakeItem extends BaseEntity {

    private Long orderId;
    private Long stockId;
    private Long locationId;
    private String locationCode;
    private Long itemId;
    private String itemName;
    private String sku;
    private String batchNo;
    private BigDecimal bookQty;
    private BigDecimal actualQty;
    private BigDecimal diffQty;
    /** 0未盘 1已盘 */
    private Integer status;
}
