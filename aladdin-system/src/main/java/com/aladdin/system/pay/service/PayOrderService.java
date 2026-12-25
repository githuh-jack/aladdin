package com.aladdin.system.pay.service;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.dao.EduAuditLogDao;
import com.aladdin.system.edu.entity.EduAuditLog;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.edu.service.EduMessageService;
import com.aladdin.system.pay.dao.PayOrderDao;
import com.aladdin.system.pay.dao.PayOrderItemDao;
import com.aladdin.system.pay.dao.PayPaymentDao;
import com.aladdin.system.pay.entity.PayOrder;
import com.aladdin.system.pay.entity.PayOrderItem;
import com.aladdin.system.pay.entity.PayPayment;
import com.aladdin.system.train.dao.TrClassDao;
import com.aladdin.system.train.dao.TrCourseDao;
import com.aladdin.system.train.dao.TrEnrollDao;
import com.aladdin.system.train.dao.TrLessonLogDao;
import com.aladdin.system.train.dao.TrPackageDao;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrClass;
import com.aladdin.system.train.entity.TrCourse;
import com.aladdin.system.train.entity.TrEnroll;
import com.aladdin.system.train.entity.TrLessonLog;
import com.aladdin.system.train.entity.TrPackage;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * 统一收费中心-订单服务
 * 订单号规则：PAY + yyyyMMdd + 6位当日流水；用户付款码为当日唯一的4位数字。
 *
 * @author cles
 * @date 2026/12/17
 */
@Service
public class PayOrderService {

    private static final Logger log = LoggerFactory.getLogger(PayOrderService.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final List<String> PAY_WAYS = List.of(
            "offline", "user_code", "afdian", "wechat", "alipay", "other");
    private static final List<String> USER_PAY_WAYS = List.of("user_code", "afdian");

    private final PayOrderDao orderDao;
    private final PayOrderItemDao itemDao;
    private final PayPaymentDao paymentDao;
    private final TrUserDao trUserDao;
    private final TrEnrollDao trEnrollDao;
    private final TrClassDao trClassDao;
    private final TrCourseDao trCourseDao;
    private final TrPackageDao trPackageDao;
    private final TrLessonLogDao trLessonLogDao;
    private final EduAuditService auditService;
    private final EduMessageService messageService;
    private final EduAuditLogDao auditLogDao;
    private final PayRefundService refundService;

    public PayOrderService(PayOrderDao orderDao, PayOrderItemDao itemDao, PayPaymentDao paymentDao,
                           TrUserDao trUserDao, TrEnrollDao trEnrollDao, TrClassDao trClassDao,
                           TrCourseDao trCourseDao, TrPackageDao trPackageDao, TrLessonLogDao trLessonLogDao,
                           EduAuditService auditService, EduMessageService messageService,
                           EduAuditLogDao auditLogDao, PayRefundService refundService) {
        this.orderDao = orderDao;
        this.itemDao = itemDao;
        this.paymentDao = paymentDao;
        this.trUserDao = trUserDao;
        this.trEnrollDao = trEnrollDao;
        this.trClassDao = trClassDao;
        this.trCourseDao = trCourseDao;
        this.trPackageDao = trPackageDao;
        this.trLessonLogDao = trLessonLogDao;
        this.auditService = auditService;
        this.messageService = messageService;
        this.auditLogDao = auditLogDao;
        this.refundService = refundService;
    }

    // ==================== 查询 ====================

    public PageResult<PayOrder> page(PageQuery pageQuery, String keyword, Integer payStatus,
                                     String payWay, String bizType, Integer source,
                                     String startDate, String endDate, Long userId) {
        expireOverdueOrders();
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String value = keyword.trim();
            wrapper.and(new QueryColumn("order_no").like(value)
                    .or(new QueryColumn("user_name").like(value))
                    .or(new QueryColumn("title").like(value))
                    .or(new QueryColumn("payer_remark").like(value))
                    .or(new QueryColumn("pay_code").eq(value)));
        }
        if (payStatus != null) {
            wrapper.and(new QueryColumn("pay_status").eq(payStatus));
        }
        if (payWay != null && !payWay.isEmpty()) {
            wrapper.and(new QueryColumn("pay_way").eq(payWay));
        }
        if (bizType != null && !bizType.isEmpty()) {
            wrapper.and(new QueryColumn("biz_type").eq(bizType));
        }
        if (source != null) {
            wrapper.and(new QueryColumn("source").eq(source));
        }
        if (userId != null) {
            wrapper.and(new QueryColumn("user_id").eq(userId));
        }
        if (startDate != null && !startDate.isEmpty()) {
            wrapper.and(new QueryColumn("sys001").ge(startDate + " 00:00:00"));
        }
        if (endDate != null && !endDate.isEmpty()) {
            wrapper.and(new QueryColumn("sys001").le(endDate + " 23:59:59"));
        }
        wrapper.and(new QueryColumn("sys005").eq(1));
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PayOrder> page = orderDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillItemSummary(page.getRecords());
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }

    public List<PayOrder> myOrders(Long userId) {
        expireOverdueOrders();
        List<PayOrder> list = orderDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .and(new QueryColumn("sys005").eq(1))
                .orderBy(new QueryColumn("id"), false)
                .limit(200));
        fillItemSummary(list);
        return list;
    }

    public Map<String, Object> detail(Long id) {
        PayOrder order = orderDao.selectOneById(id);
        if (order == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "订单不存在");
        }
        fillItemSummary(List.of(order));
        List<PayOrderItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id))
                .orderBy(new QueryColumn("id"), true));
        List<PayPayment> payments = paymentDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id))
                .and(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("id"), true));
        List<EduAuditLog> logs = auditLogDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("domain").eq("pay"))
                .and(new QueryColumn("biz_type").eq("pay_order"))
                .and(new QueryColumn("biz_id").eq(id))
                .orderBy(new QueryColumn("id"), true)
                .limit(100));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("order", order);
        data.put("items", items);
        data.put("payments", payments);
        data.put("logs", logs);
        return data;
    }

    public List<PayOrderItem> items(Long orderId) {
        return itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(orderId))
                .orderBy(new QueryColumn("id"), true));
    }

    // ==================== 新增订单 ====================

    /** 后台代录订单(线下支付/预留渠道)，支持录入即确认收款 */
    @Transactional(rollbackFor = Exception.class)
    public PayOrder createByOperator(Map<String, Object> body, PayAuthHelper.PayUser operator) {
        Long customerId = toLong(body.get("customerId"));
        if (customerId == null) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择付款人");
        }
        TrUser customer = trUserDao.selectOneById(customerId);
        if (customer == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "付款人不存在");
        }
        String bizType = str(body.get("bizType"));
        if (bizType == null || bizType.isEmpty()) {
            bizType = "other";
        }
        String payWay = str(body.get("payWay"));
        if (payWay == null || payWay.isEmpty()) {
            payWay = "offline";
        }
        if (!PAY_WAYS.contains(payWay)) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "不支持的支付方式");
        }
        Long enrollId = toLong(body.get("enrollId"));
        int lessons = 0;
        String title = str(body.get("title"));
        if ("train_package".equals(bizType)) {
            if (enrollId == null) {
                throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "课时订单请选择报名记录");
            }
            TrEnroll enroll = trEnrollDao.selectOneById(enrollId);
            if (enroll == null || !customerId.equals(enroll.getStudentId())) {
                throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "报名记录与付款人不匹配");
            }
            lessons = body.get("lessons") == null ? 0 : Integer.parseInt(String.valueOf(body.get("lessons")));
            if (lessons <= 0) {
                throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请填写购买课时数");
            }
            if (title == null || title.isEmpty()) {
                TrClass clazz = trClassDao.selectOneById(enroll.getClassId());
                title = "课时购买-" + (clazz == null ? "培训课程" : clazz.getName());
            }
        }
        List<Map<String, Object>> rawItems = listOf(body.get("items"));
        BigDecimal amount = toDecimal(body.get("amount"), null);
        if (amount == null) {
            amount = sumItems(rawItems);
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "订单金额必须大于0");
        }
        PayOrder order = new PayOrder();
        order.setBizType(bizType);
        order.setBizId(enrollId);
        order.setUserId(customerId);
        order.setUserDomain("tr");
        order.setUserName(customer.getRealName());
        order.setSource(1);
        order.setPayWay(payWay);
        order.setPayStatus(PayOrder.STATUS_PENDING);
        order.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        order.setPaidAmount(BigDecimal.ZERO);
        order.setRefundAmount(BigDecimal.ZERO);
        order.setTitle(title == null || title.isEmpty() ? "后台代录收费" : title);
        order.setRemark(str(body.get("remark")));
        order.setPayerRemark(str(body.get("payerRemark")));
        order.setScreenshotFileId(toLong(body.get("screenshotFileId")));
        order.setDeliverStatus(0);
        order.setExpireTime(LocalDateTime.now().plusDays(7));
        order.setSys001(LocalDateTime.now());
        order.setSys005(1);
        insertOrder(order, false);

        if (rawItems.isEmpty()) {
            if ("train_package".equals(bizType)) {
                saveItem(order.getId(), title, "lesson", BigDecimal.valueOf(lessons), null, order.getAmount(), "");
            } else {
                saveItem(order.getId(), order.getTitle(), "fee", BigDecimal.ONE, null, order.getAmount(), "");
            }
        } else {
            for (Map<String, Object> item : rawItems) {
                BigDecimal quantity = toDecimal(item.get("quantity"), BigDecimal.ONE);
                BigDecimal unitPrice = toDecimal(item.get("unitPrice"), null);
                BigDecimal itemAmount = toDecimal(item.get("amount"), null);
                if (itemAmount == null && unitPrice != null) {
                    itemAmount = unitPrice.multiply(quantity);
                }
                if (itemAmount == null) {
                    itemAmount = BigDecimal.ZERO;
                }
                String itemName = str(item.get("itemName"));
                saveItem(order.getId(), itemName == null || itemName.isEmpty() ? order.getTitle() : itemName,
                        str(item.get("itemType")) == null ? "fee" : str(item.get("itemType")),
                        quantity, unitPrice, itemAmount, str(item.get("remark")));
            }
        }

        boolean paidNow = Boolean.parseBoolean(String.valueOf(body.get("paid")));
        String action = "后台新增订单";
        if (paidNow) {
            confirmInternal(order.getId(), body, operator.id, operator.name, false);
            action = "后台代录并确认收款";
        }
        auditService.record("pay", operator.id, operator.name, action, "pay_order", order.getId(),
                order.getOrderNo() + " " + order.getTitle() + " 金额:" + order.getAmount()
                        + " 方式:" + payWayText(payWay));
        return orderDao.selectOneById(order.getId());
    }

    /** 用户自助发起付款(付款码/爱发电)，系统分配当天唯一4位付款码 */
    @Transactional(rollbackFor = Exception.class)
    public PayOrder createByUser(Map<String, Object> body, PayAuthHelper.PayUser user) {
        if (!"tr".equals(user.domain)) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "仅培训账号可发起付款");
        }
        String title = str(body.get("title"));
        if (title == null || title.isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请填写付款用途");
        }
        BigDecimal amount = toDecimal(body.get("amount"), null);
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "付款金额必须大于0");
        }
        String payWay = str(body.get("payWay"));
        if (payWay == null || payWay.isEmpty()) {
            payWay = "user_code";
        }
        if (!USER_PAY_WAYS.contains(payWay)) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择付款码或爱发电支付");
        }
        PayOrder order = new PayOrder();
        order.setBizType("other");
        order.setUserId(user.id);
        order.setUserDomain("tr");
        order.setUserName(user.name);
        order.setSource(2);
        order.setPayWay(payWay);
        order.setPayStatus(PayOrder.STATUS_PENDING);
        order.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        order.setPaidAmount(BigDecimal.ZERO);
        order.setRefundAmount(BigDecimal.ZERO);
        order.setTitle(title);
        order.setPayerRemark(str(body.get("payerRemark")));
        order.setRemark(str(body.get("remark")));
        order.setDeliverStatus(0);
        order.setExpireTime(LocalDateTime.now().plusDays(3));
        order.setSys001(LocalDateTime.now());
        order.setSys005(1);
        insertOrder(order, true);
        saveItem(order.getId(), title, "fee", BigDecimal.ONE, null, order.getAmount(), "");
        auditService.record("pay", user.id, user.name, "用户发起付款", "pay_order", order.getId(),
                order.getOrderNo() + " " + title + " 金额:" + order.getAmount() + " 付款码:" + order.getPayCode());
        return orderDao.selectOneById(order.getId());
    }

    /** 用户标记已付款，等待管理员核实 */
    @Transactional(rollbackFor = Exception.class)
    public PayOrder userMarkPaid(Long id, String payerRemark, PayAuthHelper.PayUser user) {
        PayOrder order = requireOrder(id);
        if (!user.id.equals(order.getUserId())) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "只能操作自己的订单");
        }
        PayOrder update = new PayOrder();
        update.setPayStatus(PayOrder.STATUS_CONFIRM);
        if (payerRemark != null && !payerRemark.trim().isEmpty()) {
            update.setPayerRemark(payerRemark.trim());
        }
        int rows = orderDao.updateByQuery(update, QueryWrapper.create()
                .where(new QueryColumn("id").eq(id))
                .and(new QueryColumn("pay_status").eq(PayOrder.STATUS_PENDING))
                .and(new QueryColumn("user_id").eq(user.id)));
        if (rows == 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "订单状态已变化，请刷新后重试");
        }
        auditService.record("pay", user.id, user.name, "用户标记已付款", "pay_order", id,
                order.getOrderNo() + " 金额:" + order.getAmount() + " 付款码:" + order.getPayCode());
        return orderDao.selectOneById(id);
    }

    // ==================== 收款/退款/取消 ====================

    @Transactional(rollbackFor = Exception.class)
    public PayOrder confirm(Long id, Map<String, Object> body, PayAuthHelper.PayUser operator) {
        return confirmInternal(id, body, operator.id, operator.name, false);
    }

    /**
     * 确认收款：写入收款流水、触发培训课时发放，幂等防重复确认
     */
    @Transactional(rollbackFor = Exception.class)
    public PayOrder confirmInternal(Long id, Map<String, Object> body, Long operatorId,
                                    String operatorName, boolean system) {
        PayOrder order = requireOrder(id);
        int status = order.getPayStatus() == null ? 0 : order.getPayStatus();
        if (status == PayOrder.STATUS_PAID) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该订单已确认收款");
        }
        if (status == PayOrder.STATUS_REFUNDED) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该订单已退款，不能确认收款");
        }
        if (status == PayOrder.STATUS_CANCELED) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该订单已关闭");
        }
        String payWay = body == null ? null : str(body.get("payWay"));
        if (payWay == null || payWay.isEmpty()) {
            payWay = order.getPayWay();
        }
        if (!PAY_WAYS.contains(payWay)) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "不支持的支付方式");
        }
        Long screenshot = body == null ? null : toLong(body.get("screenshotFileId"));
        if (screenshot == null) {
            screenshot = order.getScreenshotFileId();
        }
        if ("offline".equals(payWay) && screenshot == null) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "线下收款必须上传支付截图凭证");
        }
        String tradeNo = body == null ? null : str(body.get("tradeNo"));
        String remark = body == null ? null : str(body.get("remark"));
        BigDecimal amount = order.getAmount();
        LocalDateTime now = LocalDateTime.now();

        PayOrder update = new PayOrder();
        update.setPayStatus(PayOrder.STATUS_PAID);
        update.setPayWay(payWay);
        update.setPaidAmount(amount);
        update.setPayTime(now);
        update.setConfirmBy(operatorId);
        update.setConfirmName(operatorName);
        update.setScreenshotFileId(screenshot);
        if (tradeNo != null && !tradeNo.isEmpty()) {
            update.setTradeNo(tradeNo);
        }
        if (remark != null && !remark.isEmpty()) {
            update.setPayerRemark(remark);
        }
        int rows = orderDao.updateByQuery(update, QueryWrapper.create()
                .where(new QueryColumn("id").eq(id))
                .and(new QueryColumn("pay_status").in(PayOrder.STATUS_PENDING,
                        PayOrder.STATUS_CONFIRM, PayOrder.STATUS_EXPIRED)));
        if (rows == 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "订单状态已变化，请刷新后重试");
        }

        PayPayment payment = new PayPayment();
        payment.setOrderId(id);
        payment.setOrderNo(order.getOrderNo());
        payment.setDirection(PayPayment.DIRECTION_INCOME);
        payment.setAmount(amount);
        payment.setPayWay(payWay);
        payment.setPayAccount(str(body == null ? null : body.get("payAccount")));
        payment.setTradeNo(tradeNo);
        payment.setScreenshotFileId(screenshot);
        payment.setOperatorId(operatorId);
        payment.setOperatorName(operatorName);
        payment.setStatus(1);
        payment.setRemark(system ? "爱发电自动匹配确认" : "确认收款");
        payment.setPayTime(now);
        payment.setSys001(now);
        payment.setSys005(1);
        paymentDao.insert(payment);

        deliverLessons(order, operatorId);

        String suffix = "，已发放课时";
        messageService.push("tr", operatorId, operatorName, "notice", "收款成功通知",
                "订单 " + order.getOrderNo() + " 已确认收款 " + amount + " 元（" + payWayText(payWay) + "）"
                        + ("train_package".equals(order.getBizType()) ? suffix : "。"),
                "pay_order", id, order.getUserId(), null, null);
        auditService.record("pay", operatorId, operatorName, system ? "爱发电自动确认收款" : "确认收款",
                "pay_order", id, order.getOrderNo() + " 金额:" + amount + " 方式:" + payWayText(payWay));
        return orderDao.selectOneById(id);
    }

    /**
     * 退款：登记退款流水，培训课时按退款金额比例冲减
     */
    @Transactional(rollbackFor = Exception.class)
    public PayOrder refund(Long id, Map<String, Object> body, PayAuthHelper.PayUser operator) {
        PayOrder order = requireOrder(id);
        if (order.getPayStatus() == null || order.getPayStatus() != PayOrder.STATUS_PAID) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "仅已支付订单可退款");
        }
        BigDecimal refunded = order.getRefundAmount() == null ? BigDecimal.ZERO : order.getRefundAmount();
        BigDecimal refundable = order.getAmount().subtract(refunded);
        BigDecimal amount = toDecimal(body.get("amount"), refundable);
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "退款金额必须大于0");
        }
        if (amount.compareTo(refundable) > 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "退款金额不能超过可退金额 " + refundable);
        }
        BigDecimal totalRefunded = refunded.add(amount);
        boolean fully = totalRefunded.compareTo(order.getAmount()) >= 0;
        LocalDateTime now = LocalDateTime.now();

        PayOrder update = new PayOrder();
        update.setRefundAmount(totalRefunded);
        update.setRefundTime(now);
        if (fully) {
            update.setPayStatus(PayOrder.STATUS_REFUNDED);
        }
        int rows = orderDao.updateByQuery(update, QueryWrapper.create()
                .where(new QueryColumn("id").eq(id))
                .and(new QueryColumn("pay_status").eq(PayOrder.STATUS_PAID)));
        if (rows == 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "订单状态已变化，请刷新后重试");
        }

        PayPayment payment = new PayPayment();
        payment.setOrderId(id);
        payment.setOrderNo(order.getOrderNo());
        payment.setDirection(PayPayment.DIRECTION_REFUND);
        payment.setAmount(amount);
        payment.setPayWay(str(body.get("payWay")) == null ? order.getPayWay() : str(body.get("payWay")));
        payment.setTradeNo(str(body.get("tradeNo")));
        payment.setScreenshotFileId(toLong(body.get("screenshotFileId")));
        payment.setOperatorId(operator.id);
        payment.setOperatorName(operator.name);
        payment.setStatus(1);
        payment.setRemark(str(body.get("remark")) == null ? "订单退款" : str(body.get("remark")));
        payment.setPayTime(now);
        payment.setSys001(now);
        payment.setSys005(1);
        paymentDao.insert(payment);

        // 同步登记退款单(台账)，携带渠道退款单号，供退款对账使用
        refundService.register(order, payment, body, operator);

        refundLessons(order, amount, operator.id);

        messageService.push("tr", operator.id, operator.name, "notice", "退款通知",
                "订单 " + order.getOrderNo() + " 已退款 " + amount + " 元"
                        + (fully ? "，订单已全额退款。" : "，剩余可退 " + order.getAmount().subtract(totalRefunded) + " 元。"),
                "pay_order", id, order.getUserId(), null, null);
        auditService.record("pay", operator.id, operator.name, "订单退款", "pay_order", id,
                order.getOrderNo() + " 退款:" + amount + " 累计退款:" + totalRefunded);
        return orderDao.selectOneById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public PayOrder cancel(Long id, String reason, PayAuthHelper.PayUser operator, boolean ownerOnly) {
        PayOrder order = requireOrder(id);
        if (ownerOnly && !operator.id.equals(order.getUserId())) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "只能操作自己的订单");
        }
        PayOrder update = new PayOrder();
        update.setPayStatus(PayOrder.STATUS_CANCELED);
        if (reason != null && !reason.isEmpty()) {
            update.setRemark((order.getRemark() == null ? "" : order.getRemark() + "；") + "取消原因:" + reason);
        }
        int rows = orderDao.updateByQuery(update, QueryWrapper.create()
                .where(new QueryColumn("id").eq(id))
                .and(new QueryColumn("pay_status").in(PayOrder.STATUS_PENDING, PayOrder.STATUS_CONFIRM)));
        if (rows == 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "仅待支付/待确认订单可取消");
        }
        auditService.record("pay", operator.id, operator.name, "取消订单", "pay_order", id,
                order.getOrderNo() + (reason == null || reason.isEmpty() ? "" : " 原因:" + reason));
        return orderDao.selectOneById(id);
    }

    public PayOrder requireOrder(Long id) {
        PayOrder order = orderDao.selectOneById(id);
        if (order == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "订单不存在");
        }
        return order;
    }

    // ==================== 培训课时联动 ====================

    /** 收款成功后发放课时(按课包幂等，重复确认不会重复发放) */
    private void deliverLessons(PayOrder order, Long operatorId) {
        if (!"train_package".equals(order.getBizType())) {
            return;
        }
        if (order.getDeliverStatus() != null && order.getDeliverStatus() == 1) {
            return;
        }
        if (order.getBizId() == null) {
            return;
        }
        TrEnroll enroll = trEnrollDao.selectOneById(order.getBizId());
        if (enroll == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "报名记录不存在，课时无法发放");
        }
        int lessons = lessonCount(order.getId());
        if (lessons <= 0) {
            return;
        }
        TrPackage pkg = trPackageDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(order.getId())));
        if (pkg == null) {
            TrClass clazz = trClassDao.selectOneById(enroll.getClassId());
            TrCourse course = clazz == null ? null : trCourseDao.selectOneById(clazz.getCourseId());
            int validDays = course == null || course.getValidDays() == null ? 365 : course.getValidDays();
            pkg = new TrPackage();
            pkg.setEnrollId(enroll.getId());
            pkg.setStudentId(enroll.getStudentId());
            pkg.setClassId(enroll.getClassId());
            pkg.setOrderId(order.getId());
            pkg.setLessons(lessons);
            pkg.setRefundedLessons(0);
            pkg.setAmount(order.getAmount());
            pkg.setSource(1);
            pkg.setExpireDate(LocalDate.now().plusDays(validDays));
            pkg.setRemark("收费中心收款发放");
            pkg.setSys001(LocalDateTime.now());
            pkg.setSys005(1);
            trPackageDao.insert(pkg);
        }
        String requestNo = "PKP" + order.getId();
        Long duplicated = trLessonLogDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("request_no").eq(requestNo)));
        if (duplicated == null || duplicated == 0) {
            int total = safe(enroll.getTotalLessons());
            int used = safe(enroll.getUsedLessons());
            TrEnroll update = new TrEnroll();
            update.setId(enroll.getId());
            update.setTotalLessons(total + lessons);
            if (enroll.getStatus() == null || enroll.getStatus() == 0 || enroll.getStatus() == 3) {
                update.setStatus(1);
            }
            trEnrollDao.update(update);
            TrLessonLog lessonLog = new TrLessonLog();
            lessonLog.setEnrollId(enroll.getId());
            lessonLog.setStudentId(enroll.getStudentId());
            lessonLog.setClassId(enroll.getClassId());
            lessonLog.setChangeType(1);
            lessonLog.setDelta(lessons);
            lessonLog.setBalanceAfter(total + lessons - used);
            lessonLog.setRequestNo(requestNo);
            lessonLog.setOperatorId(operatorId);
            lessonLog.setRemark("收费中心收款发放课时");
            lessonLog.setSys001(LocalDateTime.now());
            lessonLog.setSys005(1);
            trLessonLogDao.insert(lessonLog);
        }
        PayOrder update = new PayOrder();
        update.setDeliverStatus(1);
        orderDao.updateByQuery(update, QueryWrapper.create().where(new QueryColumn("id").eq(order.getId())));
    }

    /** 退款按金额比例冲减未使用课时 */
    private void refundLessons(PayOrder order, BigDecimal refundAmount, Long operatorId) {
        if (!"train_package".equals(order.getBizType()) || order.getBizId() == null) {
            return;
        }
        TrPackage pkg = trPackageDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(order.getId())));
        if (pkg == null) {
            return;
        }
        int pkgLessons = safe(pkg.getLessons());
        int available = pkgLessons - safe(pkg.getRefundedLessons());
        if (available <= 0 || order.getAmount() == null || order.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return;
        }
        TrEnroll enroll = trEnrollDao.selectOneById(order.getBizId());
        if (enroll == null) {
            return;
        }
        int lessons = refundAmount.multiply(BigDecimal.valueOf(pkgLessons))
                .divide(order.getAmount(), 0, RoundingMode.HALF_UP).intValue();
        lessons = Math.max(1, Math.min(lessons, available));
        int total = safe(enroll.getTotalLessons());
        int used = safe(enroll.getUsedLessons());
        int newTotal = Math.max(used, total - lessons);
        int actual = total - newTotal;
        if (actual <= 0) {
            return;
        }
        TrEnroll update = new TrEnroll();
        update.setId(enroll.getId());
        update.setTotalLessons(newTotal);
        if (newTotal - used == 0) {
            update.setStatus(3);
        }
        trEnrollDao.update(update);
        pkg.setRefundedLessons(safe(pkg.getRefundedLessons()) + actual);
        trPackageDao.update(pkg);
        TrLessonLog lessonLog = new TrLessonLog();
        lessonLog.setEnrollId(enroll.getId());
        lessonLog.setStudentId(enroll.getStudentId());
        lessonLog.setClassId(enroll.getClassId());
        lessonLog.setChangeType(3);
        lessonLog.setDelta(-actual);
        lessonLog.setBalanceAfter(newTotal - used);
        lessonLog.setRequestNo("RF" + order.getId() + "_" + System.currentTimeMillis());
        lessonLog.setOperatorId(operatorId);
        lessonLog.setRemark("收费中心退款冲减课时");
        lessonLog.setSys001(LocalDateTime.now());
        lessonLog.setSys005(1);
        trLessonLogDao.insert(lessonLog);
    }

    /** 用户发起的付款单超过有效期自动置为已过期 */
    private void expireOverdueOrders() {
        try {
            PayOrder update = new PayOrder();
            update.setPayStatus(PayOrder.STATUS_EXPIRED);
            orderDao.updateByQuery(update, QueryWrapper.create()
                    .where(new QueryColumn("pay_status").in(PayOrder.STATUS_PENDING, PayOrder.STATUS_CONFIRM))
                    .and(new QueryColumn("source").eq(2))
                    .and(new QueryColumn("expire_time").isNotNull())
                    .and(new QueryColumn("expire_time").lt(LocalDateTime.now())));
        } catch (Exception e) {
            log.warn("过期付款单处理失败: {}", e.getMessage());
        }
    }

    private int lessonCount(Long orderId) {
        List<PayOrderItem> items = items(orderId);
        int sum = items.stream()
                .filter(i -> "lesson".equals(i.getItemType()))
                .map(i -> i.getQuantity() == null ? 0 : i.getQuantity().intValue())
                .reduce(0, Integer::sum);
        return sum;
    }

    // ==================== 工具 ====================

    /** 订单号 PAY+yyyyMMdd+6位当日流水，唯一键冲突时重试 */
    private void insertOrder(PayOrder order, boolean withCode) {
        for (int i = 0; i < 8; i++) {
            order.setId(null);
            order.setOrderNo(nextOrderNo(i));
            if (withCode) {
                order.setPayCode(randomCode());
                order.setPayCodeDate(LocalDate.now());
            }
            try {
                orderDao.insert(order);
                return;
            } catch (Exception e) {
                if (!isDuplicateKey(e)) {
                    throw e;
                }
                log.warn("收费订单号/付款码冲突，重试第{}次: {}", i + 1, e.getMessage());
            }
        }
        throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "订单号生成失败，请重试");
    }

    /** 当日流水号：已存在订单数 + 1 + 重试偏移 */
    private String nextOrderNo(int offset) {
        String prefix = "PAY" + LocalDate.now().format(DAY);
        Long count = orderDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_no").likeLeft(prefix)));
        long next = (count == null ? 0 : count) + 1 + offset;
        return prefix + String.format("%06d", next);
    }

    /** 当天唯一4位付款码 */
    private String randomCode() {
        return String.valueOf(ThreadLocalRandom.current().nextInt(1000, 10000));
    }

    private boolean isDuplicateKey(Throwable e) {
        Throwable cause = e;
        while (cause != null) {
            if (cause instanceof DuplicateKeyException) {
                return true;
            }
            String message = cause.getMessage();
            if (message != null && (message.contains("Duplicate entry") || message.contains("uk_"))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private void saveItem(Long orderId, String name, String type, BigDecimal quantity,
                          BigDecimal unitPrice, BigDecimal amount, String remark) {
        PayOrderItem item = new PayOrderItem();
        item.setOrderId(orderId);
        item.setItemName(name == null ? "" : name);
        item.setItemType(type == null ? "fee" : type);
        item.setQuantity(quantity);
        item.setUnitPrice(unitPrice);
        item.setAmount(amount == null ? BigDecimal.ZERO : amount);
        item.setRemark(remark);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        itemDao.insert(item);
    }

    private void fillItemSummary(List<PayOrder> orders) {
        if (orders == null || orders.isEmpty()) {
            return;
        }
        List<Long> ids = orders.stream().map(PayOrder::getId).filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return;
        }
        List<PayOrderItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").in(ids)));
        Map<Long, List<PayOrderItem>> grouped = items.stream()
                .collect(Collectors.groupingBy(PayOrderItem::getOrderId));
        for (PayOrder order : orders) {
            List<PayOrderItem> list = grouped.getOrDefault(order.getId(), new ArrayList<>());
            order.setItems(list);
            order.setItemSummary(list.stream()
                    .sorted(Comparator.comparing(PayOrderItem::getId))
                    .map(i -> i.getItemName() + (i.getQuantity() != null
                            && i.getQuantity().compareTo(BigDecimal.ONE) > 0
                            ? " x" + i.getQuantity().stripTrailingZeros().toPlainString() : ""))
                    .collect(Collectors.joining("、")));
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> listOf(Object value) {
        if (value instanceof List) {
            List<Map<String, Object>> result = new ArrayList<>();
            for (Object item : (List<Object>) value) {
                if (item instanceof Map) {
                    result.add((Map<String, Object>) item);
                }
            }
            return result;
        }
        return new ArrayList<>();
    }

    private BigDecimal sumItems(List<Map<String, Object>> items) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Map<String, Object> item : items) {
            BigDecimal amount = toDecimal(item.get("amount"), null);
            if (amount == null) {
                BigDecimal quantity = toDecimal(item.get("quantity"), BigDecimal.ONE);
                BigDecimal unitPrice = toDecimal(item.get("unitPrice"), BigDecimal.ZERO);
                amount = quantity.multiply(unitPrice);
            }
            sum = sum.add(amount);
        }
        return sum;
    }

    public static String payWayText(String payWay) {
        if (payWay == null) {
            return "";
        }
        switch (payWay) {
            case "offline":
                return "线下支付";
            case "user_code":
                return "付款码";
            case "afdian":
                return "爱发电";
            case "wechat":
                return "微信支付";
            case "alipay":
                return "支付宝";
            default:
                return "其他";
        }
    }

    public static String statusText(Integer status) {
        if (status == null) {
            return "";
        }
        switch (status) {
            case PayOrder.STATUS_PENDING:
                return "待支付";
            case PayOrder.STATUS_CONFIRM:
                return "待确认";
            case PayOrder.STATUS_PAID:
                return "已支付";
            case PayOrder.STATUS_REFUNDED:
                return "已退款";
            case PayOrder.STATUS_CANCELED:
                return "已取消";
            case PayOrder.STATUS_EXPIRED:
                return "已过期";
            default:
                return "";
        }
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }

    private String str(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private Long toLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BigDecimal toDecimal(Object value, BigDecimal defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "金额格式不正确");
        }
    }
}
