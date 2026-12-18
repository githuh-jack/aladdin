package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 培训系统-排课
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_schedule")
public class TrSchedule extends BaseEntity {

    private Long classId;
    private Integer lessonNo;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime startTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;
    private String room;
    private Long teacherId;
    /** 0未上课 1已上课 2已取消 */
    private Integer status;

    @Column(ignore = true)
    private String className;
    @Column(ignore = true)
    private String courseName;
    @Column(ignore = true)
    private String teacherName;
}
