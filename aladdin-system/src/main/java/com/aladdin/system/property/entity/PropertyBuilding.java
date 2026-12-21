package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 物业管理-楼栋
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_building")
public class PropertyBuilding extends BaseEntity {

    private Long projectId;
    private String projectName;
    /** 住宅/写字楼/商业 */
    private String buildingType;
    private String code;
    private String name;
    private String address;
    /** 楼层数 */
    private Integer floors;
    /** 单元数 */
    private Integer units;
    private String manager;
    private String phone;
    /** 1启用 0停用 */
    private Integer status;
    private String remark;
}
