package com.aladdin.system.wms.controller;

import com.aladdin.common.core.domain.R;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 仓储管理系统-报表分析
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/wms/report")
public class WmsReportController {

    private final JdbcTemplate jdbcTemplate;

    public WmsReportController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/summary")
    public R<Map<String, Object>> summary() {
        String sql = """
                SELECT
                  (SELECT COUNT(*) FROM wms_warehouse WHERE sys005 = 1 AND status = 1) AS warehouseCount,
                  (SELECT COUNT(*) FROM wms_item WHERE sys005 = 1 AND status = 1) AS itemCount,
                  (SELECT COALESCE(SUM(qty), 0) FROM wms_stock WHERE sys005 = 1) AS stockQty,
                  (SELECT COALESCE(SUM(qty * cost_price), 0) FROM wms_stock WHERE sys005 = 1) AS stockValue,
                  (SELECT COUNT(*) FROM wms_stock WHERE sys005 = 1 AND qty > 0
                     AND expiry_date IS NOT NULL AND expiry_date <= DATE_ADD(CURDATE(), INTERVAL 90 DAY)) AS expiringCount,
                  (SELECT COALESCE(SUM(change_qty), 0) FROM wms_stock_log
                     WHERE sys005 = 1 AND biz_type = '入库' AND DATE(sys001) = CURDATE()) AS todayInboundQty,
                  (SELECT COALESCE(-SUM(change_qty), 0) FROM wms_stock_log
                     WHERE sys005 = 1 AND biz_type = '出库' AND DATE(sys001) = CURDATE()) AS todayOutboundQty
                """;
        Map<String, Object> data = new LinkedHashMap<>(jdbcTemplate.queryForMap(sql));
        Integer lowStockCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM wms_item i
                WHERE i.sys005 = 1 AND i.status = 1 AND i.safety_stock > 0
                  AND COALESCE((SELECT SUM(s.qty - s.locked_qty) FROM wms_stock s
                                WHERE s.item_id = i.id AND s.sys005 = 1), 0) < i.safety_stock
                """, Integer.class);
        data.put("lowStockCount", lowStockCount == null ? 0 : lowStockCount);
        return R.ok(data);
    }

    @GetMapping("/trend")
    public R<List<Map<String, Object>>> trend(@RequestParam(defaultValue = "7") Integer days) {
        int range = days == null ? 7 : Math.max(1, Math.min(90, days));
        String sql = String.format("""
                SELECT DATE(sys001) AS statDate,
                       COALESCE(SUM(CASE WHEN biz_type = '入库' THEN change_qty ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN biz_type = '出库' THEN -change_qty ELSE 0 END), 0) AS outbound
                FROM wms_stock_log
                WHERE sys005 = 1 AND sys001 >= DATE_SUB(CURDATE(), INTERVAL %d DAY)
                GROUP BY DATE(sys001)
                ORDER BY statDate
                """, range);
        return R.ok(jdbcTemplate.queryForList(sql));
    }

    @GetMapping("/by-warehouse")
    public R<List<Map<String, Object>>> byWarehouse() {
        String sql = """
                SELECT w.id, w.code, w.name,
                       COALESCE(SUM(s.qty), 0) AS qty,
                       COALESCE(SUM(s.qty * s.cost_price), 0) AS value,
                       COUNT(DISTINCT s.item_id) AS itemCount,
                       COUNT(DISTINCT s.location_id) AS locationCount
                FROM wms_warehouse w
                LEFT JOIN wms_stock s ON s.warehouse_id = w.id AND s.sys005 = 1
                WHERE w.sys005 = 1
                GROUP BY w.id, w.code, w.name
                ORDER BY qty DESC
                """;
        return R.ok(jdbcTemplate.queryForList(sql));
    }

    @GetMapping("/low-stock")
    public R<List<Map<String, Object>>> lowStock() {
        String sql = """
                SELECT i.id, i.sku, i.name, i.unit, i.safety_stock AS safetyStock,
                       COALESCE(SUM(s.qty - s.locked_qty), 0) AS available
                FROM wms_item i
                LEFT JOIN wms_stock s ON s.item_id = i.id AND s.sys005 = 1
                WHERE i.sys005 = 1 AND i.status = 1 AND i.safety_stock > 0
                GROUP BY i.id, i.sku, i.name, i.unit, i.safety_stock
                HAVING available < i.safety_stock
                ORDER BY available ASC
                LIMIT 10
                """;
        return R.ok(jdbcTemplate.queryForList(sql));
    }

    @GetMapping("/expiring")
    public R<List<Map<String, Object>>> expiring() {
        String sql = """
                SELECT id, item_name AS itemName, sku, batch_no AS batchNo,
                       location_code AS locationCode, qty, expiry_date AS expiryDate
                FROM wms_stock
                WHERE sys005 = 1 AND qty > 0 AND expiry_date IS NOT NULL
                  AND expiry_date <= DATE_ADD(CURDATE(), INTERVAL 90 DAY)
                ORDER BY expiry_date ASC
                LIMIT 10
                """;
        return R.ok(jdbcTemplate.queryForList(sql));
    }
}
