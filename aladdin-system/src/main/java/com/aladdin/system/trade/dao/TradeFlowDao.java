package com.aladdin.system.trade.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.trade.entity.TradeFlow;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface TradeFlowDao extends BaseDao<TradeFlow> {

    @Select("SELECT COALESCE(SUM(amount), 0) FROM trade_flow WHERE flow_type = #{flowType}")
    BigDecimal sumAmount(@Param("flowType") String flowType);

    @Select("SELECT COALESCE(SUM(amount), 0) FROM trade_flow " +
            "WHERE flow_type = #{flowType} AND sys001 >= #{start}")
    BigDecimal sumAmountSince(@Param("flowType") String flowType, @Param("start") LocalDateTime start);

    /** 每日支付金额趋势 */
    @Select("SELECT DATE(sys001) AS day, COALESCE(SUM(amount), 0) AS amount FROM trade_flow " +
            "WHERE flow_type = '支付' AND sys001 >= #{start} GROUP BY DATE(sys001) ORDER BY day")
    List<Map<String, Object>> dailyPaySince(@Param("start") LocalDateTime start);
}
