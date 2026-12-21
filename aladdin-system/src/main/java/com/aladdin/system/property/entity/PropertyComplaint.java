package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 物业管理-投诉建议
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_complaint")
public class PropertyComplaint extends BaseEntity {

    private String complaintNo;
    private Long ownerId;
    private String ownerName;
    private String phone;
    private String buildingName;
    private String roomNo;
    /** 投诉/建议/咨询 */
    private String type;
    private String title;
    private String content;
    /** 0待处理 1处理中 2已处理 */
    private Integer status;
    private String handler;
    private String reply;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime handleTime;
}
