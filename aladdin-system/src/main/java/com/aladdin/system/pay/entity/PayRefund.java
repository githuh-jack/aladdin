package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 统一收费中心-退款单(退款台账)
 * 与 pay_payment(direction=2) 一一对应，额外记录渠道退款单号与渠道退款状态，
 * 作为退款对账的内部依据。
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_refund")
public class PayRefund extends BaseEntity {

    /** 渠道退款状态：0待处理 1处理中 2已退款 3退款失败 */
    public static final int CHANNEL_PENDING = 0;
    public static final int CHANNEL_PROCESSING = 1;
    public static final int CHANNEL_SUCCESS = 2;
    public static final int CHANNEL_FAILED = 3;

    /** 确认状态：0待确认 1已确认 2已作废 */
    public static final int CONFIRM_PENDING = 0;
    public static final int CONFIRM_DONE = 1;
    public static final int CONFIRM_VOID = 2;

    /** 退款单号 RF+yyyyMMdd+6位流水 */
    private String refundNo;
    /** 对应收退款流水 pay_payment.id */
    private Long paymentId;
    private Long orderId;
    private String orderNo;
    private Long userId;
    private String userName;
    private BigDecimal amount;
    private String payWay;
    /** 渠道退款单号 */
    private String channelRefundNo;
    /** 渠道原支付交易号 */
    private String channelTradeNo;
    /** 渠道退款状态 0待处理 1处理中 2已退款 3退款失败 */
    private Integer channelStatus;
    /** 确认状态 0待确认 1已确认 2已作废 */
    private Integer confirmStatus;
    private Long screenshotFileId;
    private Long operatorId;
    private String operatorName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime refundTime;
    private String remark;
}
