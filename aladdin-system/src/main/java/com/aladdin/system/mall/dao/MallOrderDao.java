package com.aladdin.system.mall.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.mall.entity.MallOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface MallOrderDao extends BaseDao<MallOrder> {

    /** 待发货 -> 已取消，原子判断状态，避免重复取消重复返还积分 */
    @Update("UPDATE mall_order SET status = 3, cancel_time = NOW() " +
            "WHERE id = #{id} AND status = 0 AND sys005 = 1")
    int cancelIfPending(@Param("id") Long id);

    /** 已发货/已完成 -> 已退款，原子判断状态，避免重复退款 */
    @Update("UPDATE mall_order SET status = 4, refund_time = NOW(), refund_remark = #{remark} " +
            "WHERE id = #{id} AND status IN (1, 2) AND sys005 = 1")
    int refundIfShipped(@Param("id") Long id, @Param("remark") String remark);
}
