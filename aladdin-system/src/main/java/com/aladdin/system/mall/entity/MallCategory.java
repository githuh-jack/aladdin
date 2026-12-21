package com.aladdin.system.mall.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 积分兑换商城-商品分类
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("mall_category")
public class MallCategory extends BaseEntity {

    private String name;
    private Integer sort;
    /** 1启用 0停用 */
    private Integer status;
    private String remark;
}
