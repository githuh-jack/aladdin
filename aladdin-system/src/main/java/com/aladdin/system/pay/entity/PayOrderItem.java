package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 统一收费中心-订单明细
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_order_item")
public class PayOrderItem extends BaseEntity {

    private Long orderId;
    private String itemName;
    /** lesson课时 fee费用 other其他 */
    private String itemType;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal amount;
    private String remark;
}
