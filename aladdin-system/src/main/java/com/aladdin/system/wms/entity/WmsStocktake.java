package com.aladdin.system.wms.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 仓储管理系统-盘点单
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("wms_stocktake")
public class WmsStocktake extends BaseEntity {

    private String orderNo;
    private Long warehouseId;
    private String warehouseName;
    /** 0待盘点 1盘点中 2已完成 3已取消 */
    private Integer status;
    private Long creatorId;
    private String creatorName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime startTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishTime;
    private String remark;
    private Integer itemCount;
    private Integer diffCount;
}
