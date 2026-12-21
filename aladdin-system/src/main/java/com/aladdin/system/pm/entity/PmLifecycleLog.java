package com.aladdin.system.pm.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 项目管理系统-生命周期操作记录(需求/任务/用例/缺陷通用)
 *
 * @author cles
 * @date 2026/11/26
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pm_lifecycle_log")
public class PmLifecycleLog extends BaseEntity {

    /** story/task/case/bug */
    private String bizType;
    private Long bizId;
    /** create/edit/claim/start/done/close/reopen/forward/resolve/verify/execute/worklog */
    private String action;
    /** 操作人/转交前负责人 */
    private Long fromUserId;
    /** 转交后负责人/领取人 */
    private Long toUserId;
    /** 工时(小时) */
    private BigDecimal hours;
    /** 备注说明 */
    private String remark;

    @Column(ignore = true)
    private String fromUserName;
    @Column(ignore = true)
    private String toUserName;
}
