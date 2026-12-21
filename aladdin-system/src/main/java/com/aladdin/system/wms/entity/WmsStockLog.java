package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 仓储管理系统-库存流水
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_stock_log")
public class WmsStockLog extends BaseEntity {

    /** 入库 出库 盘点 调整 */
    private String bizType;
    private String bizNo;
    private Long warehouseId;
    private Long locationId;
    private String locationCode;
    private Long itemId;
    private String itemName;
    private String sku;
    private String batchNo;
    private BigDecimal changeQty;
    private BigDecimal beforeQty;
    private BigDecimal afterQty;
    private String operator;
    private String remark;
}
