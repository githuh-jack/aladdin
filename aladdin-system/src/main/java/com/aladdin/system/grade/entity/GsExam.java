package com.aladdin.system.grade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 成绩系统-考试
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("gs_exam")
public class GsExam extends BaseEntity {

    private String name;
    /** 学期，如 2026-2027-1 */
    private String term;
    private Long classId;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate examDate;
    /** 0草稿(学生不可见) 1已发布 */
    private Integer status;
    private Long publisherId;
    private LocalDateTime publishTime;

    @Column(ignore = true)
    private String className;
    @Column(ignore = true)
    private Long scoreCount;
}
