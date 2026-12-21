package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 仓储管理系统-库区
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_zone")
public class WmsZone extends BaseEntity {

    private Long warehouseId;
    private String code;
    private String name;
    /** 收货区 存储区 拣货区 发货区 */
    private String zoneType;
    private Integer status;
    private String remark;
}
