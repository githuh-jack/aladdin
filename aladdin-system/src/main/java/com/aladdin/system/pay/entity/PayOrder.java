package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 统一收费中心-收费订单
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_order")
public class PayOrder extends BaseEntity {

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_CONFIRM = 1;
    public static final int STATUS_PAID = 2;
    public static final int STATUS_REFUNDED = 3;
    public static final int STATUS_CANCELED = 4;
    public static final int STATUS_EXPIRED = 5;

    private String orderNo;
    /** 业务类型 train_package课时 fee学杂费 other其他 */
    private String bizType;
    /** 业务id(培训报名id) */
    private Long bizId;
    /** 付款用户(tr_user.id) */
    private Long userId;
    private String userDomain;
    private String userName;
    /** 1后台代录 2用户发起 */
    private Integer source;
    /** offline/user_code/afdian/wechat/alipay/other */
    private String payWay;
    /** 0待支付 1待确认 2已支付 3已退款 4已取消 5已过期 */
    private Integer payStatus;
    /** 应收金额 */
    private BigDecimal amount;
    /** 实收金额 */
    private BigDecimal paidAmount;
    private BigDecimal refundAmount;
    /** 当天唯一4位付款码 */
    private String payCode;
    private LocalDate payCodeDate;
    private String payerRemark;
    /** 第三方交易号 */
    private String tradeNo;
    private Long screenshotFileId;
    private LocalDateTime expireTime;
    private LocalDateTime payTime;
    private Long confirmBy;
    private String confirmName;
    private LocalDateTime refundTime;
    private String title;
    private String remark;
    /** 0未发放 1已发放 */
    private Integer deliverStatus;

    @Column(ignore = true)
    private String itemSummary;
    @Column(ignore = true)
    private List<PayOrderItem> items;
}
