package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 物业管理-费用账单
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_fee")
public class PropertyFee extends BaseEntity {

    private String billNo;
    private Long ownerId;
    private String ownerName;
    private String projectName;
    private String buildingName;
    private String roomNo;
    /** 物业费/水费/电费/停车费/其他 */
    private String feeType;
    private BigDecimal amount;
    /** 账期，如 2026-11 */
    private String period;
    /** 0待缴费 1已缴费 2已逾期 3已退费 */
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime payTime;
    private String payMethod;
    /** 滞纳金 */
    private BigDecimal lateFee;
    /** 退费金额 */
    private BigDecimal refundAmount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime refundTime;
    private String refundRemark;
    private String remark;
}
