package com.aladdin.system.trade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 网上交易-资金流水
 *
 * @author cles
 * @date 2026/12/01
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("trade_flow")
public class TradeFlow extends BaseEntity {

    private String orderNo;
    private String customerName;
    /** 支付 / 退款 */
    private String flowType;
    /** 支付为正，退款为负 */
    private BigDecimal amount;
    private String payMethod;
    private String operator;
    private String remark;
}
