package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 仓储管理系统-库位
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_location")
public class WmsLocation extends BaseEntity {

    private Long warehouseId;
    private Long zoneId;
    private String code;
    private String name;
    /** 货架 地堆 托盘 */
    private String locationType;
    private Integer capacity;
    private Integer status;
    private String remark;
}
