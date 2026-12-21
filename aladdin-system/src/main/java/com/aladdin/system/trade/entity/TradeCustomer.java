package com.aladdin.system.trade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 网上交易-买家
 *
 * @author cles
 * @date 2026/12/01
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("trade_customer")
public class TradeCustomer extends BaseEntity {

    private String name;
    private String phone;
    private String address;
    /** 已支付订单数 */
    private Integer orderCount;
    /** 累计消费金额(元) */
    private BigDecimal totalSpent;
    /** 1正常 0停用 */
    private Integer status;
    private String remark;
}
