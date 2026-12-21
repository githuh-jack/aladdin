package com.aladdin.system.trade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 网上交易-商品分类
 *
 * @author cles
 * @date 2026/12/01
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("trade_category")
public class TradeCategory extends BaseEntity {

    private String name;
    private Integer sort;
    /** 1启用 0停用 */
    private Integer status;
    private String remark;
}
