package com.aladdin.system.property.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 物业管理-车辆进出记录
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("property_parking_record")
public class PropertyParkingRecord extends BaseEntity {

    private String plateNo;
    /** 临时/月租/年租 */
    private String vehicleType;
    private String ownerName;
    private String roomNo;
    private String parkingSpace;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime entryTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime exitTime;
    private Integer durationMinutes;
    private BigDecimal amount;
    /** 0在场 1已离场 */
    private Integer status;
    /** 0未缴费 1已缴费 */
    private Integer payStatus;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime payTime;
    private String payMethod;
    private String remark;
}
