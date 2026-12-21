package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 物业管理-房屋
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_room")
public class PropertyRoom extends BaseEntity {

    private Long buildingId;
    private String buildingName;
    private String projectName;
    private String roomNo;
    private Integer floor;
    private BigDecimal area;
    /** 住宅/办公室/商铺/车位/工位 */
    private String roomType;
    /** 1空置 2已入住 3维修中 */
    private Integer status;
    private Long ownerId;
    private String ownerName;
    private String remark;
}
