package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 企业管理系统-员工档案（入职管理）
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_employee")
public class OaEmployee extends BaseEntity {

    private String employeeNo;
    private String name;
    private String gender;
    private String phone;
    private String idCard;
    private String deptName;
    private String position;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate entryDate;
    /** 0试用期 1在职 2已离职 */
    private Integer status;
    @JsonFormat(pattern = "yyyy-MM-dd", timezone = "GMT+8")
    private LocalDate leaveDate;
    private String education;
    private String email;
    private String remark;
}
