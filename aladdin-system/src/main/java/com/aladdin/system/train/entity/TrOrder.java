package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 培训系统-收费订单
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_order")
public class TrOrder extends BaseEntity {

    private String orderNo;
    private Long studentId;
    private Long classId;
    private Long courseId;
    /** 实收金额(元) */
    private BigDecimal amount;
    /** 0待支付 1已支付 2已退款 */
    private Integer payStatus;
    /** cash/wechat/alipay/transfer */
    private String payType;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime payTime;
    private BigDecimal refundAmount;
    private String remark;

    @Column(ignore = true)
    private String studentName;
    @Column(ignore = true)
    private String courseName;
    @Column(ignore = true)
    private String className;
}
