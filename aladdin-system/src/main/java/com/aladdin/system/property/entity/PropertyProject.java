package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 物业管理-物业项目（住宅小区/写字楼）
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_project")
public class PropertyProject extends BaseEntity {

    private String code;
    private String name;
    /** 住宅小区/写字楼/商业园区 */
    private String projectType;
    private String address;
    private String manager;
    private String phone;
    /** 占地面积/建筑面积 */
    private BigDecimal area;
    /** 1启用 0停用 */
    private Integer status;
    private String remark;
}
