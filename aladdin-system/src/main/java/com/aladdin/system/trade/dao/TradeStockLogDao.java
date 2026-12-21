package com.aladdin.system.trade.dao;

import com.aladdin.system.trade.entity.TradeStockLog;
import com.mybatisflex.core.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 网上交易-库存流水
 *
 * @author cles
 * @date 2026/12/01
 */
@Mapper
public interface TradeStockLogDao extends BaseMapper<TradeStockLog> {
}
