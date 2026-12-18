package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 统一收费中心-爱发电订单(回调/同步归档)
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_afdian_order")
public class PayAfdianOrder extends BaseEntity {

    public static final int MATCH_UNMATCHED = 0;
    public static final int MATCH_MATCHED = 1;
    public static final int MATCH_IGNORED = 2;

    private String afdianNo;
    private String buyerId;
    private String planTitle;
    private String remark;
    private BigDecimal amount;
    /** 爱发电状态 2=已支付 */
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime paidTime;
    private String rawJson;
    /** 0待匹配 1已匹配 2已忽略 */
    private Integer matchStatus;
    private Long orderId;
}
