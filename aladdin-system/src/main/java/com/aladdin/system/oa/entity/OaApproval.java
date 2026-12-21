package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 企业管理系统-审批单
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_approval")
public class OaApproval extends BaseEntity {

    private String approvalNo;
    /** 类型: leave请假 expense报销 purchase采购 seal用章 travel出差 other其他 */
    private String type;
    private String title;
    private Long applicantId;
    private String applicantName;
    private String deptName;
    private BigDecimal amount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime startTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime endTime;
    private String content;
    /** 0待审批 1已通过 2已驳回 3已撤销 */
    private Integer status;
    private Long currentApproverId;
    private String currentApproverName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishTime;
    private String remark;
}
