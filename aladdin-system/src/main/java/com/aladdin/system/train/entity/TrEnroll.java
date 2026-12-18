package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 培训系统-报名及课时账户(余额 = total_lessons - used_lessons)
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_enroll")
public class TrEnroll extends BaseEntity {

    private Long classId;
    private Long studentId;
    private Long courseId;
    private Long orderId;
    /** 累计购买课时 */
    private Integer totalLessons;
    /** 已消耗课时 */
    private Integer usedLessons;
    /** 1在读 2停课 3已结课 */
    private Integer status;

    @Column(ignore = true)
    private String studentName;
    @Column(ignore = true)
    private String courseName;
    @Column(ignore = true)
    private String className;
    @Column(ignore = true)
    private Integer remainLessons;
    @Column(ignore = true)
    private String orderNo;
}
