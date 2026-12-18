package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 统一收费中心-收退款流水
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_payment")
public class PayPayment extends BaseEntity {

    public static final int DIRECTION_INCOME = 1;
    public static final int DIRECTION_REFUND = 2;

    private Long orderId;
    private String orderNo;
    /** 1收款 2退款 */
    private Integer direction;
    private BigDecimal amount;
    private String payWay;
    private String payAccount;
    private String tradeNo;
    private Long screenshotFileId;
    private Long operatorId;
    private String operatorName;
    private Integer status;
    private String remark;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime payTime;
}
