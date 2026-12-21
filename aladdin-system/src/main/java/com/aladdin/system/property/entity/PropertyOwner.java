package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 物业管理-业主档案
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_owner")
public class PropertyOwner extends BaseEntity {

    private String name;
    private String phone;
    private String idCard;
    private Long buildingId;
    private String buildingName;
    private String projectName;
    /** 企业名称（写字楼租户/企业业主） */
    private String company;
    private String roomNo;
    /** 业主/租户/企业 */
    private String ownerType;
    /** 1正常 0停用 */
    private Integer status;
    private String remark;
}
