package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 企业管理系统-合同
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_contract")
public class OaContract extends BaseEntity {

    private String contractNo;
    private String name;
    /** 销售 采购 服务 其他 */
    private String contractType;
    private String counterparty;
    private BigDecimal amount;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate signDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
    private Long ownerId;
    private String ownerName;
    /** 1履行中 2已完成 3已终止 */
    private Integer status;
    private String fileUrl;
    private String remark;
}
