package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.R;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 物业管理-物业概览
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/stat")
public class PropertyStatController {

    private final JdbcTemplate jdbcTemplate;

    public PropertyStatController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/overview")
    public R<Map<String, Object>> overview() {
        String sql = """
                SELECT
                  (SELECT COUNT(*) FROM property_project WHERE sys005 = 1 AND status = 1) AS projectCount,
                  (SELECT COUNT(*) FROM property_project WHERE sys005 = 1 AND status = 1 AND project_type = '住宅小区') AS residentialProjectCount,
                  (SELECT COUNT(*) FROM property_project WHERE sys005 = 1 AND status = 1 AND project_type = '写字楼') AS officeProjectCount,
                  (SELECT COUNT(*) FROM property_building WHERE sys005 = 1 AND status = 1) AS buildingCount,
                  (SELECT COUNT(*) FROM property_room WHERE sys005 = 1) AS roomCount,
                  (SELECT COUNT(*) FROM property_room WHERE sys005 = 1 AND status = 2) AS occupiedCount,
                  (SELECT COUNT(*) FROM property_room WHERE sys005 = 1 AND status = 1) AS vacantCount,
                  (SELECT COUNT(*) FROM property_owner WHERE sys005 = 1 AND status = 1) AS ownerCount,
                  (SELECT COUNT(*) FROM property_repair WHERE sys005 = 1 AND status = 0) AS pendingRepairCount,
                  (SELECT COUNT(*) FROM property_repair WHERE sys005 = 1 AND status = 1) AS processingRepairCount,
                  (SELECT COUNT(*) FROM property_repair WHERE sys005 = 1 AND status = 2) AS completedRepairCount,
                  (SELECT COUNT(*) FROM property_fee WHERE sys005 = 1 AND status = 0) AS pendingFeeCount,
                  (SELECT COUNT(*) FROM property_fee WHERE sys005 = 1 AND status = 2) AS overdueFeeCount,
                  (SELECT COALESCE(SUM(amount), 0) FROM property_fee
                     WHERE sys005 = 1 AND period = DATE_FORMAT(CURDATE(), '%Y-%m')) AS monthBillAmount,
                  (SELECT COALESCE(SUM(amount), 0) FROM property_fee
                     WHERE sys005 = 1 AND status = 1 AND period = DATE_FORMAT(CURDATE(), '%Y-%m')) AS monthPaidAmount,
                  (SELECT COALESCE(SUM(amount), 0) FROM property_fee WHERE sys005 = 1) AS receivableAmount,
                  (SELECT COALESCE(SUM(amount + COALESCE(late_fee, 0)), 0) FROM property_fee
                     WHERE sys005 = 1 AND status = 1) AS receivedAmount,
                  (SELECT COALESCE(SUM(amount), 0) FROM property_fee
                     WHERE sys005 = 1 AND status IN (0, 2)) AS outstandingAmount,
                  (SELECT COALESCE(SUM(amount), 0) FROM property_fee
                     WHERE sys005 = 1 AND status = 2) AS overdueAmount,
                  (SELECT COUNT(*) FROM property_visitor WHERE sys005 = 1 AND DATE(visit_time) = CURDATE()) AS todayVisitorCount,
                  (SELECT COUNT(*) FROM property_visitor WHERE sys005 = 1 AND status = 0) AS visitingCount
                """;
        Map<String, Object> data = new LinkedHashMap<>(jdbcTemplate.queryForMap(sql));
        java.math.BigDecimal receivable = toDecimal(data.get("receivableAmount"));
        java.math.BigDecimal received = toDecimal(data.get("receivedAmount"));
        java.math.BigDecimal overdue = toDecimal(data.get("overdueAmount"));
        java.math.BigDecimal monthBill = toDecimal(data.get("monthBillAmount"));
        java.math.BigDecimal monthPaid = toDecimal(data.get("monthPaidAmount"));
        data.put("collectionRate", rate(received, receivable));
        data.put("overdueRate", rate(overdue, receivable));
        data.put("monthCollectionRate", rate(monthPaid, monthBill));
        data.put("refundAmount", jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(refund_amount), 0) FROM property_fee WHERE sys005 = 1 AND status = 3",
                java.math.BigDecimal.class));
        List<Map<String, Object>> recentRepairs = jdbcTemplate.queryForList("""
                SELECT id, repair_no AS repairNo, owner_name AS ownerName, building_name AS buildingName,
                       room_no AS roomNo, repair_type AS repairType, title, status, sys001
                FROM property_repair WHERE sys005 = 1 AND status IN (0, 1)
                ORDER BY id DESC LIMIT 6
                """);
        List<Map<String, Object>> pendingFees = jdbcTemplate.queryForList("""
                SELECT id, bill_no AS billNo, owner_name AS ownerName, building_name AS buildingName,
                       room_no AS roomNo, fee_type AS feeType, amount, period, status
                FROM property_fee WHERE sys005 = 1 AND status IN (0, 2)
                ORDER BY id DESC LIMIT 6
                """);
        List<Map<String, Object>> roomTypeStats = jdbcTemplate.queryForList("""
                SELECT room_type AS roomType, COUNT(*) AS count
                FROM property_room WHERE sys005 = 1
                GROUP BY room_type
                """);
        data.put("recentRepairs", recentRepairs);
        data.put("pendingFees", pendingFees);
        data.put("roomTypeStats", roomTypeStats);
        return R.ok(data);
    }

    private java.math.BigDecimal toDecimal(Object value) {
        if (value == null) {
            return java.math.BigDecimal.ZERO;
        }
        return new java.math.BigDecimal(String.valueOf(value));
    }

    /** 百分比，保留两位小数 */
    private java.math.BigDecimal rate(java.math.BigDecimal part, java.math.BigDecimal total) {
        if (total == null || total.signum() <= 0) {
            return java.math.BigDecimal.ZERO;
        }
        return part.multiply(new java.math.BigDecimal("100"))
                .divide(total, 2, java.math.RoundingMode.HALF_UP);
    }
}
