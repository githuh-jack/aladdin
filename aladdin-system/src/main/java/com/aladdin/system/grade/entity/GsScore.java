package com.aladdin.system.grade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 成绩系统-分数
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("gs_score")
public class GsScore extends BaseEntity {

    private Long examId;
    private Long subjectId;
    private Long studentId;
    private Long classId;
    private BigDecimal score;
    private String remark;
    /** 0正常 1缺考 2免考 3缓考 */
    private Integer scoreStatus;

    @Column(ignore = true)
    private String studentName;
    @Column(ignore = true)
    private String subjectName;
    @Column(ignore = true)
    private BigDecimal fullScore;
    /** 班级排名(同考试同科目) */
    @Column(ignore = true)
    private Integer classRank;
}
