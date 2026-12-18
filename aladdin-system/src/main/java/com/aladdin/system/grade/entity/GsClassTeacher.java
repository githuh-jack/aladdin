package com.aladdin.system.grade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 成绩系统-班级任课老师
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("gs_class_teacher")
public class GsClassTeacher extends BaseEntity {

    private Long classId;
    private Long teacherId;
}
