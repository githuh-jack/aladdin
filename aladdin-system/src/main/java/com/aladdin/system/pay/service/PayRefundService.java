package com.aladdin.system.pay.service;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.pay.dao.PayRefundDao;
import com.aladdin.system.pay.entity.PayOrder;
import com.aladdin.system.pay.entity.PayPayment;
import com.aladdin.system.pay.entity.PayRefund;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 统一收费中心-退款单台账
 * 退款单号规则：RF + yyyyMMdd + 6位当日流水，与退款流水 pay_payment(direction=2) 一一对应。
 * 退款走渠道时，先由退款登记(或无接口渠道由财务人工登记)写入渠道退款单号，
 * 对账时以 channel_refund_no 优先匹配渠道退款明细。
 *
 * @author cles
 * @date 2026/12/24
 */
@Service
public class PayRefundService {

    private static final Logger log = LoggerFactory.getLogger(PayRefundService.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final PayRefundDao refundDao;
    private final EduAuditService auditService;

    public PayRefundService(PayRefundDao refundDao, EduAuditService auditService) {
        this.refundDao = refundDao;
        this.auditService = auditService;
    }

    // ==================== 查询 ====================

    public PageResult<PayRefund> page(PageQuery pageQuery, String keyword, String payWay,
                                      Integer channelStatus, String startDate, String endDate) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String value = keyword.trim();
            wrapper.and(new QueryColumn("refund_no").like(value)
                    .or(new QueryColumn("order_no").like(value))
                    .or(new QueryColumn("channel_refund_no").like(value))
                    .or(new QueryColumn("user_name").like(value)));
        }
        if (payWay != null && !payWay.isEmpty()) {
            wrapper.and(new QueryColumn("pay_way").eq(payWay));
        }
        if (channelStatus != null) {
            wrapper.and(new QueryColumn("channel_status").eq(channelStatus));
        }
        if (startDate != null && !startDate.isEmpty()) {
            wrapper.and(new QueryColumn("refund_time").ge(startDate + " 00:00:00"));
        }
        if (endDate != null && !endDate.isEmpty()) {
            wrapper.and(new QueryColumn("refund_time").le(endDate + " 23:59:59"));
        }
        wrapper.and(new QueryColumn("sys005").eq(1));
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PayRefund> page = refundDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }

    // ==================== 登记 ====================

    /**
     * 退款流程内登记退款单(与退款流水同事务)。
     * body 可携带 channelRefundNo/channelTradeNo/channelStatus/confirmStatus。
     */
    @Transactional(rollbackFor = Exception.class)
    public PayRefund register(PayOrder order, PayPayment payment, Map<String, Object> body,
                             PayAuthHelper.PayUser operator) {
        String payWay = payment.getPayWay() == null || payment.getPayWay().isEmpty()
                ? (order == null ? "" : str(order.getPayWay())) : payment.getPayWay();
        LocalDateTime now = LocalDateTime.now();
        for (int i = 0; i < 5; i++) {
            PayRefund refund = new PayRefund();
            refund.setRefundNo(nextRefundNo(i));
            refund.setPaymentId(payment.getId());
            refund.setOrderId(payment.getOrderId() != null ? payment.getOrderId()
                    : (order == null ? null : order.getId()));
            refund.setOrderNo(payment.getOrderNo() == null || payment.getOrderNo().isEmpty()
                    ? (order == null ? "" : str(order.getOrderNo())) : payment.getOrderNo());
            refund.setUserId(order == null ? null : order.getUserId());
            refund.setUserName(order == null ? "" : str(order.getUserName()));
            refund.setAmount(payment.getAmount() == null ? BigDecimal.ZERO : payment.getAmount());
            refund.setPayWay(payWay);
            refund.setChannelRefundNo(str(body == null ? null : body.get("channelRefundNo")));
            refund.setChannelTradeNo(str(body == null ? null : body.get("channelTradeNo")));
            refund.setChannelStatus(intValue(body == null ? null : body.get("channelStatus"),
                    PayRefund.CHANNEL_SUCCESS));
            refund.setConfirmStatus(intValue(body == null ? null : body.get("confirmStatus"),
                    PayRefund.CONFIRM_DONE));
            refund.setScreenshotFileId(payment.getScreenshotFileId());
            refund.setOperatorId(operator == null ? payment.getOperatorId() : operator.id);
            refund.setOperatorName(operator == null ? str(payment.getOperatorName()) : operator.name);
            refund.setRefundTime(payment.getPayTime() == null ? now : payment.getPayTime());
            refund.setRemark(str(payment.getRemark()));
            refund.setSys001(now);
            refund.setSys005(1);
            try {
                refundDao.insert(refund);
                return refund;
            } catch (Exception e) {
                if (!isDuplicateKey(e)) {
                    throw e;
                }
                log.warn("退款单号冲突，重试第{}次: {}", i + 1, e.getMessage());
            }
        }
        throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "退款单号生成失败，请重试");
    }

    /** 人工登记/更新渠道退款单号与渠道状态(无退款接口的渠道对账前置动作) */
    @Transactional(rollbackFor = Exception.class)
    public PayRefund updateChannel(Long id, Map<String, Object> body, PayAuthHelper.PayUser operator) {
        PayRefund refund = refundDao.selectOneById(id);
        if (refund == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "退款单不存在");
        }
        String channelRefundNo = str(body.get("channelRefundNo"));
        if (channelRefundNo.isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请填写渠道退款单号");
        }
        refund.setChannelRefundNo(channelRefundNo);
        String channelTradeNo = str(body.get("channelTradeNo"));
        if (!channelTradeNo.isEmpty()) {
            refund.setChannelTradeNo(channelTradeNo);
        }
        if (body.get("channelStatus") != null) {
            refund.setChannelStatus(intValue(body.get("channelStatus"), PayRefund.CHANNEL_SUCCESS));
        }
        String remark = str(body.get("remark"));
        if (!remark.isEmpty()) {
            refund.setRemark(remark);
        }
        refundDao.update(refund);
        auditService.record("pay", operator.id, operator.name, "登记渠道退款单号", "pay_refund", id,
                refund.getRefundNo() + " 渠道退款单号:" + channelRefundNo);
        return refund;
    }

    // ==================== 内部工具 ====================

    /** 当日流水号：已存在退款单数 + 1 + 重试偏移 */
    private String nextRefundNo(int offset) {
        String prefix = "RF" + LocalDate.now().format(DAY);
        Long count = refundDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("refund_no").like(prefix)));
        long next = (count == null ? 0 : count) + 1 + offset;
        return prefix + String.format("%06d", next);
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

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private Integer intValue(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (Exception e) {
            return defaultValue;
        }
    }
}
