package com.aladdin.system.mall.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 积分兑换商城-会员积分账户
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("mall_member")
public class MallMember extends BaseEntity {

    private String memberNo;
    private String name;
    private String phone;
    /** 当前可用积分 */
    private Integer points;
    /** 累计获得积分 */
    private Integer totalPoints;
    /** 累计使用积分 */
    private Integer usedPoints;
    /** 1正常 0停用 */
    private Integer status;
    private String remark;
}
