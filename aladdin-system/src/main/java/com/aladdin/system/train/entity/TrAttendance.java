package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 培训系统-考勤(按排课与报名账户记录)
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_attendance")
public class TrAttendance extends BaseEntity {

    private Long scheduleId;
    private Long enrollId;
    private Long studentId;
    private Long classId;
    /** 1到课 2请假 3缺勤 */
    private Integer status;
    private String remark;

    @Column(ignore = true)
    private String studentName;
}
