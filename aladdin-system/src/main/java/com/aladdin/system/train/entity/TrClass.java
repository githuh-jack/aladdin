package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;

/**
 * 培训系统-开班班级
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_class")
public class TrClass extends BaseEntity {

    private Long courseId;
    private String name;
    private Long teacherId;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
    private Integer capacity;
    /** 1开班 0停班 */
    private Integer status;

    @Column(ignore = true)
    private String courseName;
    @Column(ignore = true)
    private String teacherName;
    @Column(ignore = true)
    private Long enrollCount;
    @Column(ignore = true)
    private Long lessonCount;
}
