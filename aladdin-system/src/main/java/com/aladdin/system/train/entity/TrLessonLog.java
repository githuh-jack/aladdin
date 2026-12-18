package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 培训系统-课时流水(只增不改，余额变动唯一凭证)
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_lesson_log")
public class TrLessonLog extends BaseEntity {

    private Long enrollId;
    private Long studentId;
    private Long classId;
    /** 消课对应的排课id */
    private Long lessonId;
    /** 1报名发放 2消课 3退费扣减 4赠送 5人工调整 */
    private Integer changeType;
    /** 正数增加 负数减少 */
    private Integer delta;
    private Integer balanceAfter;
    /** 幂等键 */
    private String requestNo;
    private Long operatorId;
    private String remark;

    @Column(ignore = true)
    private String studentName;
    @Column(ignore = true)
    private String className;
    @Column(ignore = true)
    private Integer lessonNo;
}
