package com.aladdin.system.trade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 网上交易-交易订单
 *
 * @author cles
 * @date 2026/12/01
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("trade_order")
public class TradeOrder extends BaseEntity {

    private String orderNo;
    private Long customerId;
    private String customerName;
    private String phone;
    private String address;
    private Long goodsId;
    private String goodsName;
    private String categoryName;
    /** 成交单价(元) */
    private BigDecimal price;
    private Integer quantity;
    /** 订单金额(元) */
    private BigDecimal totalAmount;
    /** 支付方式 */
    private String payMethod;
    /** 0待支付 1待发货 2已发货 3已完成 4已取消 5已退款 */
    private Integer status;
    private String expressCompany;
    private String expressNo;
    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime payTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime shipTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime cancelTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime refundTime;
}
