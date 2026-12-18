package com.aladdin.system.edu.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 教学域-操作审计
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("edu_audit_log")
public class EduAuditLog extends BaseEntity {

    /** gs成绩系统 / tr培训系统 */
    private String domain;
    private Long operatorId;
    private String operatorName;
    private String action;
    private String bizType;
    private Long bizId;
    private String detail;
}
