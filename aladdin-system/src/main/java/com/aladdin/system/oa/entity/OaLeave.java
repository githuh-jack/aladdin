package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 企业管理系统-请假申请
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_leave")
public class OaLeave extends BaseEntity {

    private String leaveNo;
    private Long employeeId;
    private String employeeName;
    private String deptName;
    /** 事假/病假/年假/调休/婚假/产假 */
    private String leaveType;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime startTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime endTime;
    private BigDecimal days;
    private String reason;
    /** 0待审批 1已通过 2已驳回 3已撤销 */
    private Integer status;
    private String approver;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime approveTime;
    private String approveRemark;
}
