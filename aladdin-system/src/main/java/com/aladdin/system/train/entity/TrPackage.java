package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 培训系统-课包(每次报名/续费的购买批次，订单与课时发放的唯一凭证)
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_package")
public class TrPackage extends BaseEntity {

    private Long enrollId;
    private Long studentId;
    private Long classId;
    private Long orderId;
    /** 本次购买课时 */
    private Integer lessons;
    /** 已退课时 */
    private Integer refundedLessons;
    private BigDecimal amount;
    /** 1首报 2续费 3赠送 */
    private Integer source;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate expireDate;
    private String remark;

    @Column(ignore = true)
    private String studentName;
    @Column(ignore = true)
    private String orderNo;
}
