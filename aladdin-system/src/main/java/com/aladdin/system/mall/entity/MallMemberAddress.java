package com.aladdin.system.mall.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 积分兑换商城-会员收货地址
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("mall_member_address")
public class MallMemberAddress extends BaseEntity {

    private Long memberId;
    private String memberName;
    private String contactName;
    private String phone;
    private String province;
    private String city;
    private String district;
    private String detailAddress;
    private String postalCode;
    /** 1默认地址 0普通地址 */
    private Integer isDefault;
    private String remark;
}
