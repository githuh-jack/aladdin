package com.aladdin.system.mall.controller;

import com.aladdin.common.core.domain.R;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 积分兑换商城-商城概览
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/mall/stat")
public class MallStatController {

    private final JdbcTemplate jdbcTemplate;

    public MallStatController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview() {
        String sql = """
                SELECT
                  (SELECT COUNT(*) FROM mall_goods WHERE sys005 = 1) AS goodsCount,
                  (SELECT COUNT(*) FROM mall_goods WHERE sys005 = 1 AND status = 1) AS onSaleCount,
                  (SELECT COUNT(*) FROM mall_member WHERE sys005 = 1) AS memberCount,
                  (SELECT COALESCE(SUM(points), 0) FROM mall_member WHERE sys005 = 1) AS totalMemberPoints,
                  (SELECT COUNT(*) FROM mall_order WHERE sys005 = 1) AS orderCount,
                  (SELECT COUNT(*) FROM mall_order WHERE sys005 = 1 AND status = 0) AS pendingShipCount,
                  (SELECT COUNT(*) FROM mall_order WHERE sys005 = 1 AND status = 2) AS completedCount,
                  (SELECT COUNT(*) FROM mall_order WHERE sys005 = 1 AND DATE(sys001) = CURDATE()) AS todayOrderCount,
                  (SELECT COALESCE(SUM(total_points), 0) FROM mall_order
                     WHERE sys005 = 1 AND status IN (0, 1, 2) AND DATE(sys001) = CURDATE()) AS todayUsedPoints,
                  (SELECT COALESCE(SUM(exchanged), 0) FROM mall_goods WHERE sys005 = 1) AS totalExchanged
                """;
        Map<String, Object> data = new LinkedHashMap<>(jdbcTemplate.queryForMap(sql));
        List<Map<String, Object>> recentOrders = jdbcTemplate.queryForList("""
                SELECT id, order_no AS orderNo, member_name AS memberName, goods_name AS goodsName,
                       total_points AS totalPoints, status, sys001
                FROM mall_order WHERE sys005 = 1
                ORDER BY id DESC LIMIT 8
                """);
        List<Map<String, Object>> topGoods = jdbcTemplate.queryForList("""
                SELECT id, name, points, stock, exchanged
                FROM mall_goods WHERE sys005 = 1
                ORDER BY exchanged DESC, id DESC LIMIT 5
                """);
        data.put("recentOrders", recentOrders);
        data.put("topGoods", topGoods);
        return R.ok(data);
    }

    /** 近N天兑换订单趋势 */
    @GetMapping("/trend")
    public R<List<Map<String, Object>>> trend(Integer days) {
        int range = days == null ? 7 : Math.max(1, Math.min(90, days));
        String sql = String.format("""
                SELECT DATE(sys001) AS statDate,
                       COUNT(*) AS orderCount,
                       COALESCE(SUM(total_points), 0) AS totalPoints
                FROM mall_order
                WHERE sys005 = 1 AND sys001 >= DATE_SUB(CURDATE(), INTERVAL %d DAY)
                GROUP BY DATE(sys001)
                ORDER BY statDate
                """, range);
        return R.ok(jdbcTemplate.queryForList(sql));
    }
}
