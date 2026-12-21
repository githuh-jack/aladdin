package com.aladdin.system.trade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 网上交易-商品
 *
 * @author cles
 * @date 2026/12/01
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("trade_goods")
public class TradeGoods extends BaseEntity {

    private String name;
    private Long categoryId;
    private String categoryName;
    private String cover;
    /** 售价(元) */
    private BigDecimal price;
    private Integer stock;
    /** 累计销量 */
    private Integer sales;
    /** 1上架 0下架 */
    private Integer status;
    private String description;
    private String remark;
}
