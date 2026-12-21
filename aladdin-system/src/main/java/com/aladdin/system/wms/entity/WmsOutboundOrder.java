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
 * 仓储管理系统-出库单
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_outbound_order")
public class WmsOutboundOrder extends BaseEntity {

    private String orderNo;
    /** 销售出库 领料出库 其他出库 */
    private String orderType;
    private Long warehouseId;
    private String warehouseName;
    private String customer;
    /** 0待分配 1待拣货 2已拣货 3已发货 4已取消 */
    private Integer status;
    private Long creatorId;
    private String creatorName;
    private String picker;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime shipTime;
    private String remark;
    private Integer itemCount;
    private BigDecimal totalQty;

    @Column(ignore = true)
    private List<WmsOutboundItem> items;
}
