package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 仓储管理系统-库存
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_stock")
public class WmsStock extends BaseEntity {

    private Long warehouseId;
    private String warehouseName;
    private Long locationId;
    private String locationCode;
    private Long itemId;
    private String itemName;
    private String sku;
    private String unit;
    private String batchNo;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate productionDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate expiryDate;
    private BigDecimal qty;
    private BigDecimal lockedQty;
    private BigDecimal costPrice;
}
