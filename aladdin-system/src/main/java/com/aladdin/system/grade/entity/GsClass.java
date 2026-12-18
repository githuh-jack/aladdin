package com.aladdin.system.grade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 成绩系统-班级
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("gs_class")
public class GsClass extends BaseEntity {

    private String name;
    /** 年级，如 2026级 */
    private String gradeYear;
    private Long headTeacherId;
    private Integer sort;
    /** 1启用 0停用 */
    private Integer status;

    @Column(ignore = true)
    private String headTeacherName;
    @Column(ignore = true)
    private Long studentCount;
    /** 任课老师id集合(编辑用) */
    @Column(ignore = true)
    private java.util.List<Long> teacherIds;
    /** 任课老师姓名(展示用) */
    @Column(ignore = true)
    private String teacherNames;
}
