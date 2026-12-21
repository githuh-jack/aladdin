package com.aladdin.system.mall.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 积分兑换商城-积分流水
 *
 * @author cles
 * @date 2026/11/30
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("mall_points_log")
public class MallPointsLog extends BaseEntity {

    private Long memberId;
    private String memberName;
    /** 变动积分，正数增加负数扣减 */
    private Integer changePoints;
    private Integer beforePoints;
    private Integer afterPoints;
    /** 兑换/调整/取消返还 */
    private String bizType;
    private String bizNo;
    private String remark;
    private String operator;
}
