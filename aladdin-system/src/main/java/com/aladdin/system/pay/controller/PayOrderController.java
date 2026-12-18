package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.pay.entity.PayOrder;
import com.aladdin.system.pay.service.PayAuthHelper;
import com.aladdin.system.pay.service.PayOrderService;
import com.aladdin.system.train.dao.TrClassDao;
import com.aladdin.system.train.dao.TrCourseDao;
import com.aladdin.system.train.dao.TrEnrollDao;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrClass;
import com.aladdin.system.train.entity.TrCourse;
import com.aladdin.system.train.entity.TrEnroll;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 统一收费中心-订单管理(后台)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/order")
public class PayOrderController {

    private final PayOrderService orderService;
    private final PayAuthHelper auth;
    private final TrUserDao trUserDao;
    private final TrEnrollDao trEnrollDao;
    private final TrClassDao trClassDao;
    private final TrCourseDao trCourseDao;

    public PayOrderController(PayOrderService orderService, PayAuthHelper auth, TrUserDao trUserDao,
                              TrEnrollDao trEnrollDao, TrClassDao trClassDao, TrCourseDao trCourseDao) {
        this.orderService = orderService;
        this.auth = auth;
        this.trUserDao = trUserDao;
        this.trEnrollDao = trEnrollDao;
        this.trClassDao = trClassDao;
        this.trCourseDao = trCourseDao;
    }

    @GetMapping("/page")
    public R<PageResult<PayOrder>> page(PageQuery pageQuery,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Integer payStatus,
                                        @RequestParam(required = false) String payWay,
                                        @RequestParam(required = false) String bizType,
                                        @RequestParam(required = false) Integer source,
                                        @RequestParam(required = false) String startDate,
                                        @RequestParam(required = false) String endDate,
                                        @RequestParam(required = false) Long userId) {
        auth.require(PayAuthHelper.ORDER_VIEW);
        return R.ok(orderService.page(pageQuery, keyword, payStatus, payWay, bizType, source,
                startDate, endDate, userId));
    }

    @GetMapping("/detail/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        auth.require(PayAuthHelper.ORDER_VIEW);
        return R.ok(orderService.detail(id));
    }

    @PostMapping("/create")
    public R<PayOrder> create(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.ORDER_CREATE);
        return R.ok("订单创建成功", orderService.createByOperator(body, auth.current()));
    }

    @PostMapping("/confirm")
    public R<PayOrder> confirm(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.ORDER_CONFIRM);
        Long id = body.get("id") == null ? null : Long.valueOf(String.valueOf(body.get("id")));
        if (id == null) {
            return R.fail("请选择订单");
        }
        return R.ok("收款确认成功", orderService.confirm(id, body, auth.current()));
    }

    @PostMapping("/refund")
    public R<PayOrder> refund(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.ORDER_REFUND);
        Long id = body.get("id") == null ? null : Long.valueOf(String.valueOf(body.get("id")));
        if (id == null) {
            return R.fail("请选择订单");
        }
        return R.ok("退款登记成功", orderService.refund(id, body, auth.current()));
    }

    @PostMapping("/cancel")
    public R<PayOrder> cancel(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.ORDER_CONFIRM);
        Long id = body.get("id") == null ? null : Long.valueOf(String.valueOf(body.get("id")));
        if (id == null) {
            return R.fail("请选择订单");
        }
        return R.ok("订单已取消", orderService.cancel(id, str(body.get("reason")), auth.current(), false));
    }

    /** 付款人选择(培训用户) */
    @GetMapping("/customers")
    public R<List<Map<String, Object>>> customers(@RequestParam(required = false) String keyword) {
        auth.require(PayAuthHelper.ORDER_CREATE);
        QueryWrapper wrapper = QueryWrapper.create()
                .where(new QueryColumn("status").eq(1));
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(new QueryColumn("real_name").like(keyword)
                    .or(new QueryColumn("username").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("id"), true).limit(100);
        List<Map<String, Object>> list = trUserDao.selectListByQuery(wrapper).stream().map(u -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", u.getId());
            item.put("realName", u.getRealName());
            item.put("username", u.getUsername());
            item.put("role", u.getRole());
            return item;
        }).collect(Collectors.toList());
        return R.ok(list);
    }

    /** 学员可购买的报名记录(课时订单联动) */
    @GetMapping("/enroll-options")
    public R<List<Map<String, Object>>> enrollOptions(@RequestParam Long studentId) {
        auth.require(PayAuthHelper.ORDER_CREATE);
        List<TrEnroll> enrolls = trEnrollDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("student_id").eq(studentId))
                .and(new QueryColumn("status").in(1, 2, 3))
                .orderBy(new QueryColumn("id"), false));
        List<Long> classIds = enrolls.stream().map(TrEnroll::getClassId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, TrClass> classMap = classIds.isEmpty() ? Map.of()
                : trClassDao.selectListByIds(classIds).stream()
                .collect(Collectors.toMap(TrClass::getId, c -> c, (a, b) -> a));
        List<Long> courseIds = classMap.values().stream().map(TrClass::getCourseId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> courseMap = courseIds.isEmpty() ? Map.of()
                : trCourseDao.selectListByIds(courseIds).stream()
                .collect(Collectors.toMap(TrCourse::getId, TrCourse::getName, (a, b) -> a));
        List<Map<String, Object>> list = new ArrayList<>();
        for (TrEnroll enroll : enrolls) {
            TrClass clazz = classMap.get(enroll.getClassId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", enroll.getId());
            item.put("classId", enroll.getClassId());
            item.put("className", clazz == null ? "" : clazz.getName());
            item.put("courseName", clazz == null ? "" : courseMap.getOrDefault(clazz.getCourseId(), ""));
            item.put("totalLessons", enroll.getTotalLessons());
            item.put("usedLessons", enroll.getUsedLessons());
            item.put("remainLessons", (enroll.getTotalLessons() == null ? 0 : enroll.getTotalLessons())
                    - (enroll.getUsedLessons() == null ? 0 : enroll.getUsedLessons()));
            list.add(item);
        }
        return R.ok(list);
    }

    /** 导出订单明细 CSV */
    @GetMapping("/export")
    public void export(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) Integer payStatus,
                       @RequestParam(required = false) String payWay,
                       @RequestParam(required = false) String bizType,
                       @RequestParam(required = false) String startDate,
                       @RequestParam(required = false) String endDate,
                       HttpServletResponse response) throws IOException {
        auth.require(PayAuthHelper.ORDER_VIEW);
        PageQuery pageQuery = new PageQuery();
        pageQuery.setLimit(5000);
        PageResult<PayOrder> result = orderService.page(pageQuery, keyword, payStatus, payWay, bizType,
                null, startDate, endDate, null);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=pay_orders.csv");
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("订单号,付款人,业务类型,订单标题,应收金额,实收金额,已退金额,状态,支付方式,来源,付款码,下单时间,支付时间,确认人,备注");
        for (PayOrder order : result.getItems()) {
            writer.println(String.join(",",
                    csv(order.getOrderNo()),
                    csv(order.getUserName()),
                    csv(bizTypeText(order.getBizType())),
                    csv(order.getTitle()),
                    money(order.getAmount()),
                    money(order.getPaidAmount()),
                    money(order.getRefundAmount()),
                    csv(PayOrderService.statusText(order.getPayStatus())),
                    csv(PayOrderService.payWayText(order.getPayWay())),
                    csv(order.getSource() != null && order.getSource() == 2 ? "用户发起" : "后台代录"),
                    csv(order.getPayCode()),
                    csv(order.getSys001() == null ? "" : order.getSys001().toString().replace('T', ' ')),
                    csv(order.getPayTime() == null ? "" : order.getPayTime().toString().replace('T', ' ')),
                    csv(order.getConfirmName()),
                    csv(order.getRemark())));
        }
        writer.flush();
    }

    private String bizTypeText(String bizType) {
        if ("train_package".equals(bizType)) {
            return "培训课时";
        }
        if ("fee".equals(bizType)) {
            return "学杂费";
        }
        return "其他";
    }

    private String money(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, BigDecimal.ROUND_HALF_UP).toPlainString();
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
