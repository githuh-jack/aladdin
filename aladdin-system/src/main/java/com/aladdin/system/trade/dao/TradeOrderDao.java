package com.aladdin.system.trade.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.trade.entity.TradeOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface TradeOrderDao extends BaseDao<TradeOrder> {

    /** 待支付 -> 已取消，原子判断状态，避免重复取消重复回补库存 */
    @Update("UPDATE trade_order SET status = 4, cancel_time = NOW() " +
            "WHERE id = #{id} AND status = 0 AND sys005 = 1")
    int cancelIfPending(@Param("id") Long id);

    /** 已支付/已发货/已完成 -> 已退款，原子判断状态，避免重复退款 */
    @Update("UPDATE trade_order SET status = 5, refund_time = NOW() " +
            "WHERE id = #{id} AND status IN (1, 2, 3) AND sys005 = 1")
    int refundIfPaid(@Param("id") Long id);
}
