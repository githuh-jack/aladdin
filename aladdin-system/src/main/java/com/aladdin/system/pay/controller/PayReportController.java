package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.system.pay.service.PayAuthHelper;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一收费中心-财务总览(收入/退款/支出/日汇总/导出)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/report")
public class PayReportController {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final JdbcTemplate jdbcTemplate;
    private final PayAuthHelper auth;

    public PayReportController(JdbcTemplate jdbcTemplate, PayAuthHelper auth) {
        this.jdbcTemplate = jdbcTemplate;
        this.auth = auth;
    }

    @GetMapping("/summary")
    public R<Map<String, Object>> summary(@RequestParam(required = false) String startDate,
                                          @RequestParam(required = false) String endDate) {
        auth.require(PayAuthHelper.REPORT_VIEW);
        String start = normalizeStart(startDate);
        String end = normalizeEnd(endDate);
        Object[] range = new Object[]{start + " 00:00:00", end + " 23:59:59"};

        Map<String, Object> totals = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) order_count, COALESCE(SUM(paid_amount),0) paid_amount, " +
                        "COALESCE(SUM(refund_amount),0) refund_amount " +
                        "FROM pay_order WHERE pay_status IN (2,3) AND sys005 = 1 AND pay_time BETWEEN ? AND ?",
                range);
        Map<String, Object> pending = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) pending_count, COALESCE(SUM(amount),0) pending_amount " +
                        "FROM pay_order WHERE pay_status IN (0,1) AND sys005 = 1 AND sys001 BETWEEN ? AND ?",
                range);
        BigDecimal expenseAmount = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(amount),0) FROM pay_expense WHERE status = 1 AND expense_date BETWEEN ? AND ?",
                BigDecimal.class, start, end);
        List<Map<String, Object>> byWay = jdbcTemplate.queryForList(
                "SELECT pay_way, COUNT(*) pay_count, COALESCE(SUM(amount),0) amount " +
                        "FROM pay_payment WHERE direction = 1 AND status = 1 AND pay_time BETWEEN ? AND ? " +
                        "GROUP BY pay_way ORDER BY amount DESC", range);
        List<Map<String, Object>> byBiz = jdbcTemplate.queryForList(
                "SELECT biz_type, COUNT(*) order_count, COALESCE(SUM(paid_amount),0) amount " +
                        "FROM pay_order WHERE pay_status IN (2,3) AND sys005 = 1 AND pay_time BETWEEN ? AND ? " +
                        "GROUP BY biz_type ORDER BY amount DESC", range);
        List<Map<String, Object>> byCategory = jdbcTemplate.queryForList(
                "SELECT category, COUNT(*) item_count, COALESCE(SUM(amount),0) amount " +
                        "FROM pay_expense WHERE status = 1 AND expense_date BETWEEN ? AND ? " +
                        "GROUP BY category ORDER BY amount DESC", start, end);

        Map<String, Map<String, Object>> days = new LinkedHashMap<>();
        mergeDay(days, jdbcTemplate.queryForList(
                "SELECT DATE_FORMAT(pay_time,'%Y-%m-%d') day, COALESCE(SUM(amount),0) amount " +
                        "FROM pay_payment WHERE direction = 1 AND status = 1 AND pay_time BETWEEN ? AND ? " +
                        "GROUP BY DATE_FORMAT(pay_time,'%Y-%m-%d')", range), "income");
        mergeDay(days, jdbcTemplate.queryForList(
                "SELECT DATE_FORMAT(pay_time,'%Y-%m-%d') day, COALESCE(SUM(amount),0) amount " +
                        "FROM pay_payment WHERE direction = 2 AND status = 1 AND pay_time BETWEEN ? AND ? " +
                        "GROUP BY DATE_FORMAT(pay_time,'%Y-%m-%d')", range), "refund");
        mergeDay(days, jdbcTemplate.queryForList(
                "SELECT DATE_FORMAT(expense_date,'%Y-%m-%d') day, COALESCE(SUM(amount),0) amount " +
                        "FROM pay_expense WHERE status = 1 AND expense_date BETWEEN ? AND ? " +
                        "GROUP BY DATE_FORMAT(expense_date,'%Y-%m-%d')", start, end), "expense");
        List<Map<String, Object>> byDay = new ArrayList<>(days.values());
        byDay.sort((a, b) -> String.valueOf(a.get("day")).compareTo(String.valueOf(b.get("day"))));

        BigDecimal paid = decimal(totals.get("paid_amount"));
        BigDecimal refund = decimal(totals.get("refund_amount"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("startDate", start);
        data.put("endDate", end);
        data.put("orderCount", totals.get("order_count"));
        data.put("paidAmount", paid);
        data.put("refundAmount", refund);
        data.put("netIncome", paid.subtract(refund));
        data.put("expenseAmount", expenseAmount == null ? BigDecimal.ZERO : expenseAmount);
        data.put("profit", paid.subtract(refund).subtract(expenseAmount == null ? BigDecimal.ZERO : expenseAmount));
        data.put("pendingCount", pending.get("pending_count"));
        data.put("pendingAmount", pending.get("pending_amount"));
        data.put("byWay", byWay);
        data.put("byBiz", byBiz);
        data.put("byCategory", byCategory);
        data.put("byDay", byDay);
        return R.ok(data);
    }

    private void mergeDay(Map<String, Map<String, Object>> days, List<Map<String, Object>> rows, String key) {
        for (Map<String, Object> row : rows) {
            String day = String.valueOf(row.get("day"));
            Map<String, Object> item = days.computeIfAbsent(day, d -> {
                Map<String, Object> created = new LinkedHashMap<>();
                created.put("day", d);
                created.put("income", BigDecimal.ZERO);
                created.put("refund", BigDecimal.ZERO);
                created.put("expense", BigDecimal.ZERO);
                return created;
            });
            item.put(key, decimal(row.get("amount")));
        }
    }

    @GetMapping("/export")
    public void export(@RequestParam(defaultValue = "orders") String type,
                       @RequestParam(required = false) String startDate,
                       @RequestParam(required = false) String endDate,
                       HttpServletResponse response) throws IOException {
        auth.require(PayAuthHelper.REPORT_VIEW);
        String start = normalizeStart(startDate) + " 00:00:00";
        String end = normalizeEnd(endDate) + " 23:59:59";
        String[] headers;
        List<Map<String, Object>> rows;
        if ("payments".equals(type)) {
            headers = new String[]{"流水号", "订单号", "方向", "金额", "支付方式", "交易号", "经办人", "时间", "备注"};
            rows = jdbcTemplate.queryForList(
                    "SELECT id, order_no, direction, amount, pay_way, trade_no, operator_name, pay_time, remark " +
                            "FROM pay_payment WHERE status = 1 AND pay_time BETWEEN ? AND ? ORDER BY id DESC", start, end);
        } else if ("expenses".equals(type)) {
            headers = new String[]{"支出单号", "分类", "金额", "支出日期", "收款方", "支付方式", "经办人", "备注"};
            rows = jdbcTemplate.queryForList(
                    "SELECT expense_no, category, amount, expense_date, payee, pay_way, operator_name, remark " +
                            "FROM pay_expense WHERE status = 1 AND expense_date BETWEEN ? AND ? ORDER BY id DESC", start, end);
        } else {
            headers = new String[]{"订单号", "付款人", "业务类型", "标题", "应收", "实收", "已退", "状态", "支付方式", "付款码", "下单时间", "支付时间"};
            rows = jdbcTemplate.queryForList(
                    "SELECT order_no, user_name, biz_type, title, amount, paid_amount, refund_amount, " +
                            "pay_status, pay_way, pay_code, sys001, pay_time FROM pay_order " +
                            "WHERE sys005 = 1 AND sys001 BETWEEN ? AND ? ORDER BY id DESC", start, end);
        }
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=pay_" + type + ".csv");
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println(String.join(",", headers));
        for (Map<String, Object> row : rows) {
            List<String> values = new ArrayList<>();
            for (Object value : row.values()) {
                values.add(csv(value == null ? "" : String.valueOf(value)));
            }
            writer.println(String.join(",", values));
        }
        writer.flush();
    }

    private BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private String normalizeStart(String value) {
        return value == null || value.isEmpty() ? LocalDate.now().withDayOfMonth(1).format(DAY) : value;
    }

    private String normalizeEnd(String value) {
        return value == null || value.isEmpty() ? LocalDate.now().format(DAY) : value;
    }

    private String csv(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
