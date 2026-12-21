package com.aladdin.system.trade.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.system.trade.dao.TradeCustomerDao;
import com.aladdin.system.trade.dao.TradeFlowDao;
import com.aladdin.system.trade.dao.TradeGoodsDao;
import com.aladdin.system.trade.dao.TradeOrderDao;
import com.aladdin.system.trade.entity.TradeGoods;
import com.aladdin.system.trade.entity.TradeOrder;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 网上交易-交易概览
 *
 * @author cles
 * @date 2026/12/01
 */
@RestController
@RequestMapping("/trade/stat")
public class TradeStatController {

    private final TradeOrderDao orderDao;
    private final TradeGoodsDao goodsDao;
    private final TradeCustomerDao customerDao;
    private final TradeFlowDao flowDao;

    public TradeStatController(TradeOrderDao orderDao, TradeGoodsDao goodsDao,
                               TradeCustomerDao customerDao, TradeFlowDao flowDao) {
        this.orderDao = orderDao;
        this.goodsDao = goodsDao;
        this.customerDao = customerDao;
        this.flowDao = flowDao;
    }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        LocalDateTime weekStart = LocalDate.now().minusDays(6).atStartOfDay();

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalOrderCount", countOrders(null));
        metrics.put("todayOrderCount", countOrders(todayStart));
        metrics.put("totalPayAmount", flowDao.sumAmount("支付"));
        metrics.put("todayPayAmount", flowDao.sumAmountSince("支付", todayStart));
        metrics.put("totalRefundAmount", flowDao.sumAmount("退款").abs());
        metrics.put("pendingPayCount", countByStatus(0));
        metrics.put("toShipCount", countByStatus(1));
        metrics.put("goodsCount", goodsDao.selectCountByQuery(QueryWrapper.create()));
        metrics.put("onSaleGoodsCount", goodsDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))));
        metrics.put("lowStockCount", goodsDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .and(new QueryColumn("stock").le(5))));
        metrics.put("customerCount", customerDao.selectCountByQuery(QueryWrapper.create()));

        List<TradeOrder> recentOrders = orderDao.selectListByQuery(QueryWrapper.create()
                .orderBy(new QueryColumn("id"), false).limit(8));
        List<TradeGoods> topGoods = goodsDao.selectListByQuery(QueryWrapper.create()
                .orderBy(new QueryColumn("sales"), false).limit(5));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("metrics", metrics);
        result.put("recentOrders", recentOrders);
        result.put("topGoods", topGoods);
        result.put("trend", buildTrend(weekStart));
        return R.ok(result);
    }

    private Long countOrders(LocalDateTime since) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (since != null) {
            wrapper.where(new QueryColumn("sys001").ge(since));
        }
        return orderDao.selectCountByQuery(wrapper);
    }

    private Long countByStatus(int status) {
        return orderDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(status)));
    }

    /** 近7日支付金额趋势，缺失日期补0 */
    private List<Map<String, Object>> buildTrend(LocalDateTime weekStart) {
        Map<String, BigDecimal> daily = new LinkedHashMap<>();
        for (Map<String, Object> row : flowDao.dailyPaySince(weekStart)) {
            Object day = row.get("day");
            Object amount = row.get("amount");
            if (day == null) {
                continue;
            }
            daily.put(day.toString(), amount == null ? BigDecimal.ZERO : new BigDecimal(amount.toString()));
        }
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            String date = LocalDate.now().minusDays(i).toString();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", date);
            item.put("amount", daily.getOrDefault(date, BigDecimal.ZERO));
            trend.add(item);
        }
        return trend;
    }
}
