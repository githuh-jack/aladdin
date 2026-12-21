package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 物业管理-门禁进出记录
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_access_record")
public class PropertyAccessRecord extends BaseEntity {

    private String personName;
    /** 业主/租户/访客/员工 */
    private String personType;
    private String roomNo;
    private String deviceName;
    /** 进入/离开 */
    private String direction;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime accessTime;
    /** 刷卡/人脸/密码/访客码 */
    private String method;
    private String remark;
}
