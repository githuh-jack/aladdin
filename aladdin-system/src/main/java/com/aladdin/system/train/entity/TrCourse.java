package com.aladdin.system.train.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 培训系统-课程
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("tr_course")
public class TrCourse extends BaseEntity {

    private String name;
    private String category;
    /** 标准课时数 */
    private Integer totalLessons;
    /** 课程售价(元) */
    private BigDecimal price;
    private String description;
    /** 1上架 0下架 */
    private Integer status;
    /** 课包有效天数 */
    private Integer validDays;
}
