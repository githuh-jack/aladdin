package com.aladdin.system.mall.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.mall.entity.MallGoods;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface MallGoodsDao extends BaseDao<MallGoods> {

    /** 原子扣减库存，返回0表示库存不足 */
    @Update("UPDATE mall_goods SET stock = stock - #{quantity}, exchanged = exchanged + #{quantity} " +
            "WHERE id = #{id} AND sys005 = 1 AND stock >= #{quantity}")
    int deductStock(@Param("id") Long id, @Param("quantity") int quantity);

    /** 原子恢复库存，已兑换数量不低于0 */
    @Update("UPDATE mall_goods SET stock = stock + #{quantity}, " +
            "exchanged = GREATEST(exchanged - #{quantity}, 0) " +
            "WHERE id = #{id} AND sys005 = 1")
    int restoreStock(@Param("id") Long id, @Param("quantity") int quantity);
}
