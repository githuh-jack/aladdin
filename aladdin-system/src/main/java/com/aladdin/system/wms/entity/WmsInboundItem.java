package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 仓储管理系统-入库单明细
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_inbound_item")
public class WmsInboundItem extends BaseEntity {

    private Long orderId;
    private Long itemId;
    private String itemName;
    private String sku;
    private String unit;
    private BigDecimal qty;
    private BigDecimal receivedQty;
    private Long locationId;
    private String locationCode;
    private String batchNo;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate productionDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate expiryDate;
}
