package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 统一收费中心-财务支出
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_expense")
public class PayExpense extends BaseEntity {

    private String expenseNo;
    /** rent房租 salary工资 teaching教学 office办公 marketing推广 equipment设备 other其他 */
    private String category;
    private BigDecimal amount;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate expenseDate;
    private String payee;
    private String payWay;
    private Long voucherFileId;
    private String remark;
    private Long operatorId;
    private String operatorName;
    /** 1有效 0已作废 */
    private Integer status;
}
