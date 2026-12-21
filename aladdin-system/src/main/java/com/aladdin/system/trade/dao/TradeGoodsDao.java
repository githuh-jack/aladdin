package com.aladdin.system.trade.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.trade.entity.TradeGoods;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface TradeGoodsDao extends BaseDao<TradeGoods> {

    /** 原子扣减库存，返回0表示库存不足 */
    @Update("UPDATE trade_goods SET stock = stock - #{quantity}, sales = sales + #{quantity} " +
            "WHERE id = #{id} AND sys005 = 1 AND stock >= #{quantity}")
    int deductStock(@Param("id") Long id, @Param("quantity") int quantity);

    /** 原子恢复库存，销量不低于0 */
    @Update("UPDATE trade_goods SET stock = stock + #{quantity}, " +
            "sales = GREATEST(sales - #{quantity}, 0) " +
            "WHERE id = #{id} AND sys005 = 1")
    int restoreStock(@Param("id") Long id, @Param("quantity") int quantity);
}
