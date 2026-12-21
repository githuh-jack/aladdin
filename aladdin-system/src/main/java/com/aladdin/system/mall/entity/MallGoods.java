package com.aladdin.system.mall.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 积分兑换商城-商品
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("mall_goods")
public class MallGoods extends BaseEntity {

    private String name;
    private Long categoryId;
    private String categoryName;
    private String cover;
    /** 所需积分 */
    private Integer points;
    private BigDecimal originalPrice;
    private Integer stock;
    /** 已兑换数量 */
    private Integer exchanged;
    /** 1上架 0下架 */
    private Integer status;
    private Integer sort;
    private String description;
    private String remark;
}
