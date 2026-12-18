package com.aladdin.system.grade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 成绩系统-科目
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("gs_subject")
public class GsSubject extends BaseEntity {

    private String name;
    private String code;
    /** 满分 */
    private BigDecimal fullScore;
    private Integer sort;
    /** 1启用 0停用 */
    private Integer status;
}
