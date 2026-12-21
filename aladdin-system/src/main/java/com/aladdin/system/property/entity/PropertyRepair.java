package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 物业管理-报修工单
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_repair")
public class PropertyRepair extends BaseEntity {

    private String repairNo;
    private Long ownerId;
    private String ownerName;
    private String phone;
    private String buildingName;
    private String roomNo;
    /** 水电/门窗/电梯/公共设施/其他 */
    private String repairType;
    private String title;
    private String content;
    /** 0待派单 1处理中 2已完成 3已取消 */
    private Integer status;
    private String handler;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime handleTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishTime;
    private String remark;
}
