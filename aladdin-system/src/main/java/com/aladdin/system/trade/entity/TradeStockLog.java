package com.aladdin.system.trade.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 网上交易-库存流水
 *
 * @author cles
 * @date 2026/12/01
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("trade_stock_log")
public class TradeStockLog extends BaseEntity {

    private Long goodsId;
    private String goodsName;
    /** 补货/调整/下单扣减/取消回补/退款回补 */
    private String changeType;
    /** 变动数量，正数入库负数出库 */
    private Integer changeQty;
    private Integer beforeStock;
    private Integer afterStock;
    /** 关联单号 */
    private String bizNo;
    private String operator;
    private String remark;
}
