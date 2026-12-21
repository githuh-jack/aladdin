package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 仓储管理系统-出库单明细
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_outbound_item")
public class WmsOutboundItem extends BaseEntity {

    private Long orderId;
    private Long itemId;
    private String itemName;
    private String sku;
    private String unit;
    private BigDecimal qty;
    private BigDecimal allocatedQty;
    private BigDecimal pickedQty;
    private Long stockId;
    private Long locationId;
    private String locationCode;
    private String batchNo;
}
