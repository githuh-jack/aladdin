package com.aladdin.system.mall.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 积分兑换商城-兑换订单
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("mall_order")
public class MallOrder extends BaseEntity {

    private String orderNo;
    private Long memberId;
    private String memberName;
    private String phone;
    private Long goodsId;
    private String goodsName;
    private String categoryName;
    /** 单品所需积分 */
    private Integer points;
    private Integer quantity;
    private Integer totalPoints;
    /** 0待发货 1已发货 2已完成 3已取消 4已退款 */
    private Integer status;
    private String receiver;
    private String address;
    private String expressCompany;
    private String expressNo;
    private String remark;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime shipTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime cancelTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime refundTime;
    private String refundRemark;
}
