package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 统一收费中心-渠道退款明细(对账导入)
 * 渠道(爱发电/微信/支付宝等)退款流水在众多渠道没有开放查询接口，
 * 由财务从渠道后台导出后导入到批次中，作为对账的外部依据。
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_recon_channel")
public class PayReconChannel extends BaseEntity {

    private Long batchId;
    /** 渠道退款单号 */
    private String channelRefundNo;
    /** 渠道侧的商户订单号(对应内部 order_no) */
    private String orderNo;
    private BigDecimal amount;
    private String payWay;
    /** 渠道退款状态，2=已退款 */
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime refundTime;
    private String remark;
}
