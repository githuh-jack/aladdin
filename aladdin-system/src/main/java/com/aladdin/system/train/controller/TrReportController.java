package com.aladdin.system.train.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 培训系统-财务统计(收款/退费/应收)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/tr/report")
public class TrReportController {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final JdbcTemplate jdbcTemplate;
    private final TrAuthHelper auth;

    public TrReportController(JdbcTemplate jdbcTemplate, TrAuthHelper auth) {
        this.jdbcTemplate = jdbcTemplate;
        this.auth = auth;
    }

    @GetMapping("/summary")
    public R<Map<String, Object>> summary(@RequestParam(required = false) String startDate,
                                          @RequestParam(required = false) String endDate) {
        auth.requireRole("finance");
        String start = normalizeStart(startDate);
        String end = normalizeEnd(endDate);
        List<Object> params = List.of(start + " 00:00:00", end + " 23:59:59");

        Map<String, Object> totals = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) order_count, " +
                        "COALESCE(SUM(amount),0) paid_amount, " +
                        "COALESCE(SUM(refund_amount),0) refund_amount " +
                        "FROM tr_order WHERE pay_status IN (1,2) AND sys005 = 1 AND pay_time BETWEEN ? AND ?",
                params.toArray());
        Object receivable = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount),0) FROM tr_order WHERE pay_status = 0 AND sys005 = 1 AND sys001 BETWEEN ? AND ?",
                BigDecimal.class, params.toArray());

        List<Map<String, Object>> byDay = jdbcTemplate.queryForList(
                "SELECT DATE_FORMAT(pay_time,'%Y-%m-%d') day, COUNT(*) order_count, " +
                        "COALESCE(SUM(amount),0) amount, COALESCE(SUM(refund_amount),0) refund_amount " +
                        "FROM tr_order WHERE pay_status IN (1,2) AND sys005 = 1 AND pay_time BETWEEN ? AND ? " +
                        "GROUP BY DATE_FORMAT(pay_time,'%Y-%m-%d') ORDER BY day",
                params.toArray());
        List<Map<String, Object>> byCourse = jdbcTemplate.queryForList(
                "SELECT c.name course_name, COUNT(*) order_count, " +
                        "COALESCE(SUM(o.amount),0) amount, COALESCE(SUM(o.refund_amount),0) refund_amount " +
                        "FROM tr_order o LEFT JOIN tr_course c ON c.id = o.course_id " +
                        "WHERE o.pay_status IN (1,2) AND o.sys005 = 1 AND o.pay_time BETWEEN ? AND ? " +
                        "GROUP BY o.course_id, c.name ORDER BY amount DESC",
                params.toArray());
        List<Map<String, Object>> byPayType = jdbcTemplate.queryForList(
                "SELECT pay_type, COUNT(*) order_count, COALESCE(SUM(amount),0) amount " +
                        "FROM tr_order WHERE pay_status IN (1,2) AND sys005 = 1 AND pay_time BETWEEN ? AND ? " +
                        "GROUP BY pay_type ORDER BY amount DESC",
                params.toArray());
        List<Map<String, Object>> byTeacher = jdbcTemplate.queryForList(
                "SELECT t.real_name teacher_name, COUNT(*) lesson_count, COALESCE(SUM(ABS(l.delta)),0) hours " +
                        "FROM tr_lesson_log l LEFT JOIN tr_class c ON c.id = l.class_id " +
                        "LEFT JOIN tr_user t ON t.id = c.teacher_id " +
                        "WHERE l.change_type = 2 AND l.sys005 = 1 AND l.sys001 BETWEEN ? AND ? " +
                        "GROUP BY c.teacher_id, t.real_name ORDER BY hours DESC",
                params.toArray());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("startDate", start);
        data.put("endDate", end);
        data.put("orderCount", totals.get("order_count"));
        data.put("paidAmount", totals.get("paid_amount"));
        data.put("refundAmount", totals.get("refund_amount"));
        data.put("receivable", receivable == null ? BigDecimal.ZERO : receivable);
        data.put("byDay", byDay);
        data.put("byCourse", byCourse);
        data.put("byPayType", byPayType);
        data.put("byTeacher", byTeacher);
        return R.ok(data);
    }

    /** 导出区间订单明细 CSV */
    @GetMapping("/export")
    public void export(@RequestParam(required = false) String startDate,
                       @RequestParam(required = false) String endDate,
                       HttpServletResponse response) throws IOException {
        auth.requireRole("finance");
        String start = normalizeStart(startDate) + " 00:00:00";
        String end = normalizeEnd(endDate) + " 23:59:59";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT o.order_no, u.real_name student_name, c.name course_name, cl.name class_name, " +
                        "o.amount, o.pay_status, o.pay_type, o.pay_time, o.refund_amount " +
                        "FROM tr_order o LEFT JOIN tr_user u ON u.id = o.student_id " +
                        "LEFT JOIN tr_course c ON c.id = o.course_id " +
                        "LEFT JOIN tr_class cl ON cl.id = o.class_id " +
                        "WHERE o.sys001 BETWEEN ? AND ? AND o.sys005 = 1 ORDER BY o.id DESC",
                start, end);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=tr_orders_" + start.substring(0, 10) + ".csv");
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("订单号,学员,课程,班级,金额,支付状态,支付方式,支付时间,已退金额");
        for (Map<String, Object> row : rows) {
            writer.println(String.join(",",
                    csv(value(row, "order_no")),
                    csv(value(row, "student_name")),
                    csv(value(row, "course_name")),
                    csv(value(row, "class_name")),
                    value(row, "amount"),
                    payStatusText(value(row, "pay_status")),
                    csv(value(row, "pay_type")),
                    value(row, "pay_time"),
                    value(row, "refund_amount")));
        }
        writer.flush();
    }

    private String normalizeStart(String value) {
        return value == null || value.isEmpty() ? LocalDate.now().withDayOfMonth(1).format(DAY) : value;
    }

    private String normalizeEnd(String value) {
        return value == null || value.isEmpty() ? LocalDate.now().format(DAY) : value;
    }

    private String payStatusText(String value) {
        if ("1".equals(value)) {
            return "已支付";
        }
        if ("2".equals(value)) {
            return "已退款";
        }
        return "待支付";
    }

    private String value(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? "" : String.valueOf(value);
    }

    private String csv(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}

