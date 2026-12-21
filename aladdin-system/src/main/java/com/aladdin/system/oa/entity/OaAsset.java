package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 企业管理系统-固定资产
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_asset")
public class OaAsset extends BaseEntity {

    private String assetNo;
    private String name;
    private String category;
    private String spec;
    private String brand;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate purchaseDate;
    private BigDecimal price;
    /** 预计使用月数(直线折旧) */
    private Integer usefulLife;
    /** 残值率(%) */
    private BigDecimal residualRate;
    /** 当前净值(按直线法计算，不落库) */
    @com.mybatisflex.annotation.Column(ignore = true)
    private BigDecimal netValue;
    /** 月折旧额(不落库) */
    @com.mybatisflex.annotation.Column(ignore = true)
    private BigDecimal monthlyDepreciation;
    private Long deptId;
    private String deptName;
    private Long keeperId;
    private String keeperName;
    private String location;
    /** 1在库 2使用中 3维修中 4已报废 */
    private Integer status;
    private String remark;
}
