package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 仓储管理系统-入库单
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_inbound_order")
public class WmsInboundOrder extends BaseEntity {

    private String orderNo;
    /** 采购入库 退货入库 其他入库 */
    private String orderType;
    private Long warehouseId;
    private String warehouseName;
    private Long supplierId;
    private String supplierName;
    /** 0待收货 1已收货 2已上架 3已取消 */
    private Integer status;
    private Long creatorId;
    private String creatorName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime receiveTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime putawayTime;
    private String remark;
    private Integer itemCount;
    private BigDecimal totalQty;

    @Column(ignore = true)
    private List<WmsInboundItem> items;
}
