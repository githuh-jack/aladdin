package com.aladdin.system.pay.service;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.pay.dao.PayOrderDao;
import com.aladdin.system.pay.dao.PayPaymentDao;
import com.aladdin.system.pay.dao.PayReconBatchDao;
import com.aladdin.system.pay.dao.PayReconChannelDao;
import com.aladdin.system.pay.dao.PayReconItemDao;
import com.aladdin.system.pay.dao.PayRefundDao;
import com.aladdin.system.pay.entity.PayOrder;
import com.aladdin.system.pay.entity.PayPayment;
import com.aladdin.system.pay.entity.PayReconBatch;
import com.aladdin.system.pay.entity.PayReconChannel;
import com.aladdin.system.pay.entity.PayReconItem;
import com.aladdin.system.pay.entity.PayRefund;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 统一收费中心-退款对账
 * 流程：建批次(账期) → 导入渠道退款明细 → 三向比对(按渠道退款单号 / 订单号+金额) → 差异处理 → 锁定 → 确认。
 * 内部依据为 pay_payment(direction=2)，渠道依据为导入的 pay_recon_channel，差异落 pay_recon_item。
 *
 * @author cles
 * @date 2026/12/24
 */
@Service
public class PayReconService {

    private static final Logger log = LoggerFactory.getLogger(PayReconService.class);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MAX_IMPORT_ROWS = 2000;

    private final PayReconBatchDao batchDao;
    private final PayReconChannelDao channelDao;
    private final PayReconItemDao itemDao;
    private final PayRefundDao refundDao;
    private final PayRefundService refundService;
    private final PayPaymentDao paymentDao;
    private final PayOrderDao orderDao;
    private final EduAuditService auditService;

    public PayReconService(PayReconBatchDao batchDao, PayReconChannelDao channelDao,
                           PayReconItemDao itemDao, PayRefundDao refundDao,
                           PayRefundService refundService, PayPaymentDao paymentDao,
                           PayOrderDao orderDao, EduAuditService auditService) {
        this.batchDao = batchDao;
        this.channelDao = channelDao;
        this.itemDao = itemDao;
        this.refundDao = refundDao;
        this.refundService = refundService;
        this.paymentDao = paymentDao;
        this.orderDao = orderDao;
        this.auditService = auditService;
    }

    // ==================== 批次 ====================

    public PageResult<PayReconBatch> page(PageQuery pageQuery, Integer status, String payWay,
                                          String startDate, String endDate) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (payWay != null && !payWay.isEmpty()) {
            wrapper.and(new QueryColumn("pay_way").eq(payWay));
        }
        if (startDate != null && !startDate.isEmpty()) {
            wrapper.and(new QueryColumn("period_end").ge(startDate));
        }
        if (endDate != null && !endDate.isEmpty()) {
            wrapper.and(new QueryColumn("period_start").le(endDate));
        }
        wrapper.and(new QueryColumn("sys005").eq(1));
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PayReconBatch> page = batchDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }

    public PayReconBatch requireBatch(Long id) {
        PayReconBatch batch = id == null ? null : batchDao.selectOneById(id);
        if (batch == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "对账批次不存在");
        }
        return batch;
    }

    public Map<String, Object> detail(Long id) {
        PayReconBatch batch = requireBatch(id);
        List<PayReconChannel> channels = channelDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(id))
                .orderBy(new QueryColumn("id"), true)
                .limit(200));
        List<PayReconItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(id))
                .orderBy(new QueryColumn("diff_type"), true)
                .orderBy(new QueryColumn("id"), true)
                .limit(300));
        List<Map<String, Object>> byType = new ArrayList<>();
        for (int type = PayReconItem.DIFF_INTERNAL_ONLY; type <= PayReconItem.DIFF_AMOUNT; type++) {
            Long count = itemDao.selectCountByQuery(QueryWrapper.create()
                    .where(new QueryColumn("batch_id").eq(id))
                    .and(new QueryColumn("diff_type").eq(type)));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("diffType", type);
            row.put("label", PayReconItem.diffTypeText(type));
            row.put("count", count == null ? 0 : count);
            byType.add(row);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("batch", batch);
        data.put("byType", byType);
        data.put("channels", channels);
        data.put("items", items);
        return data;
    }

    /** 建立对账批次(账期内同一渠道不允许重复开放批次) */
    @Transactional(rollbackFor = Exception.class)
    public PayReconBatch create(Map<String, Object> body, PayAuthHelper.PayUser operator) {
        LocalDate start = parseDate(body.get("startDate"));
        LocalDate end = parseDate(body.get("endDate"));
        if (start == null || end == null) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择对账起止日期");
        }
        if (end.isBefore(start)) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "结束日期不能早于开始日期");
        }
        String payWay = str(body.get("payWay"));
        QueryWrapper exists = QueryWrapper.create()
                .where(new QueryColumn("period_start").eq(start))
                .and(new QueryColumn("period_end").eq(end))
                .and(new QueryColumn("status").in(PayReconBatch.STATUS_OPEN, PayReconBatch.STATUS_LOCKED))
                .and(new QueryColumn("sys005").eq(1));
        if (!payWay.isEmpty()) {
            exists.and(new QueryColumn("pay_way").eq(payWay));
        }
        Long duplicated = batchDao.selectCountByQuery(exists);
        if (duplicated != null && duplicated > 0) {
            throw new BusinessException(GlobalErrorCode.DATA_DUPLICATE.getCode(), "该账期已存在未确认的对账批次");
        }

        PayReconBatch batch = new PayReconBatch();
        batch.setBatchNo(nextBatchNo());
        batch.setPeriodStart(start);
        batch.setPeriodEnd(end);
        batch.setPayWay(payWay);
        batch.setStatus(PayReconBatch.STATUS_OPEN);
        batch.setCreateBy(operator.id);
        batch.setCreateName(operator.name);
        batch.setRemark(str(body.get("remark")));
        batch.setSys001(LocalDateTime.now());
        batch.setSys005(1);
        batchDao.insert(batch);

        // 先统计内部退款规模，便于财务确认账期是否选对
        List<PayPayment> payments = internalPayments(start, end, payWay);
        BigDecimal internalAmount = BigDecimal.ZERO;
        for (PayPayment payment : payments) {
            internalAmount = internalAmount.add(nvl(payment.getAmount()));
        }
        PayReconBatch update = new PayReconBatch();
        update.setInternalCount(payments.size());
        update.setInternalAmount(internalAmount);
        update.setChannelCount(0);
        update.setChannelAmount(BigDecimal.ZERO);
        update.setMatchedCount(0);
        update.setDiffCount(0);
        update.setPendingDiffCount(0);
        batchDao.updateByQuery(update, QueryWrapper.create().where(new QueryColumn("id").eq(batch.getId())));

        auditService.record("pay", operator.id, operator.name, "建立退款对账批次", "pay_recon_batch",
                batch.getId(), batch.getBatchNo() + " 账期:" + start + "~" + end
                        + " 内部退款:" + payments.size() + "笔/" + internalAmount);
        return batchDao.selectOneById(batch.getId());
    }

    // ==================== 渠道明细导入 ====================

    /**
     * 导入渠道退款明细，支持两种方式：
     * 1) items: [{channelRefundNo, orderNo, amount, payWay, status, refundTime, remark}]
     * 2) content: CSV 文本，列顺序 渠道退款单号,订单号,金额,支付方式,退款时间,状态,备注
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> importChannel(Long batchId, Map<String, Object> body,
                                             PayAuthHelper.PayUser operator) {
        PayReconBatch batch = requireBatch(batchId);
        requireOpen(batch);
        String defaultPayWay = str(body.get("payWay"));
        if (defaultPayWay.isEmpty()) {
            defaultPayWay = str(batch.getPayWay());
        }
        List<PayReconChannel> rows = new ArrayList<>();
        Object items = body.get("items");
        if (items instanceof List) {
            for (Object raw : (List<?>) items) {
                if (raw instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> row = (Map<String, Object>) raw;
                    PayReconChannel channel = buildChannel(batchId, row.get("channelRefundNo"),
                            row.get("orderNo"), row.get("amount"), row.get("payWay"),
                            row.get("status"), row.get("refundTime"), row.get("remark"), defaultPayWay);
                    if (channel != null) {
                        rows.add(channel);
                    }
                }
            }
        }
        String content = str(body.get("content"));
        if (!content.isEmpty()) {
            String[] lines = content.split("\\r?\\n");
            for (String line : lines) {
                String text = line == null ? "" : line.trim();
                if (text.isEmpty()) {
                    continue;
                }
                String[] cells = text.split(",", -1);
                if (cells.length > 0 && (cells[0].contains("渠道退款单号") || cells[0].contains("退款单号"))) {
                    continue;
                }
                PayReconChannel channel = buildChannel(batchId, cell(cells, 0), cell(cells, 1),
                        cell(cells, 2), cell(cells, 3), cell(cells, 4), cell(cells, 5),
                        cell(cells, 6), defaultPayWay);
                if (channel != null) {
                    rows.add(channel);
                }
            }
        }
        if (rows.isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "没有可导入的渠道退款明细");
        }
        if (rows.size() > MAX_IMPORT_ROWS) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(),
                    "单次最多导入 " + MAX_IMPORT_ROWS + " 条渠道退款明细");
        }

        // 同一批次内按渠道退款单号去重(已在批次内的跳过)
        List<PayReconChannel> exists = channelDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(batchId)));
        Map<String, Boolean> seen = new LinkedHashMap<>();
        for (PayReconChannel item : exists) {
            seen.put(normalizeNo(item.getChannelRefundNo()), true);
        }
        int imported = 0;
        int skipped = 0;
        LocalDateTime now = LocalDateTime.now();
        for (PayReconChannel row : rows) {
            String key = normalizeNo(row.getChannelRefundNo());
            if (!key.isEmpty() && seen.containsKey(key)) {
                skipped++;
                continue;
            }
            row.setSys001(now);
            row.setSys005(1);
            channelDao.insert(row);
            if (!key.isEmpty()) {
                seen.put(key, true);
            }
            imported++;
        }

        refreshChannelStats(batch);
        auditService.record("pay", operator.id, operator.name, "导入渠道退款明细", "pay_recon_batch", batchId,
                batch.getBatchNo() + " 导入:" + imported + " 跳过重复:" + skipped);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("imported", imported);
        data.put("skipped", skipped);
        return data;
    }

    // ==================== 比对 ====================

    /** 三向比对，重算批次差异(会清空该批次原有差异) */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> compare(Long batchId, PayAuthHelper.PayUser operator) {
        PayReconBatch batch = requireBatch(batchId);
        requireOpen(batch);
        itemDao.deleteByQuery(QueryWrapper.create().where(new QueryColumn("batch_id").eq(batchId)));

        List<PayPayment> payments = internalPayments(batch.getPeriodStart(), batch.getPeriodEnd(),
                str(batch.getPayWay()));
        List<PayReconChannel> channels = channelDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(batchId))
                .orderBy(new QueryColumn("id"), true));
        Map<Long, PayRefund> refundMap = refundMap(payments);

        Map<String, PayReconChannel> byChannelNo = new LinkedHashMap<>();
        LinkedHashMap<Long, PayReconChannel> pool = new LinkedHashMap<>();
        for (PayReconChannel channel : channels) {
            String no = normalizeNo(channel.getChannelRefundNo());
            if (!no.isEmpty()) {
                byChannelNo.put(no, channel);
            }
            pool.put(channel.getId(), channel);
        }

        int matched = 0;
        List<PayReconItem> diffs = new ArrayList<>();
        for (PayPayment payment : payments) {
            PayRefund refund = refundMap.get(payment.getId());
            String channelNo = refund == null ? "" : normalizeNo(refund.getChannelRefundNo());
            PayReconChannel hit = channelNo.isEmpty() ? null : byChannelNo.get(channelNo);
            if (hit != null && pool.containsKey(hit.getId())) {
                pool.remove(hit.getId());
                if (sameAmount(payment.getAmount(), hit.getAmount())) {
                    matched++;
                } else {
                    diffs.add(buildDiff(batchId, PayReconItem.DIFF_AMOUNT, payment, refund, hit));
                }
                continue;
            }
            PayReconChannel same = findChannel(pool, payment, true);
            if (same != null) {
                pool.remove(same.getId());
                matched++;
                // 匹配成功后回写渠道退款单号，下次对账可直接按单号匹配
                if (refund != null && normalizeNo(refund.getChannelRefundNo()).isEmpty()) {
                    refund.setChannelRefundNo(normalizeNo(same.getChannelRefundNo()));
                    refundDao.update(refund);
                }
                continue;
            }
            PayReconChannel amountDiff = findChannel(pool, payment, false);
            if (amountDiff != null) {
                pool.remove(amountDiff.getId());
                diffs.add(buildDiff(batchId, PayReconItem.DIFF_AMOUNT, payment, refund, amountDiff));
                continue;
            }
            diffs.add(buildDiff(batchId, PayReconItem.DIFF_INTERNAL_ONLY, payment, refund, null));
        }
        for (PayReconChannel leftover : pool.values()) {
            diffs.add(buildDiff(batchId, PayReconItem.DIFF_CHANNEL_ONLY, null, null, leftover));
        }

        LocalDateTime now = LocalDateTime.now();
        for (PayReconItem item : diffs) {
            item.setSys001(now);
            item.setSys005(1);
            itemDao.insert(item);
        }

        BigDecimal internalAmount = BigDecimal.ZERO;
        for (PayPayment payment : payments) {
            internalAmount = internalAmount.add(nvl(payment.getAmount()));
        }
        BigDecimal channelAmount = BigDecimal.ZERO;
        for (PayReconChannel channel : channels) {
            channelAmount = channelAmount.add(nvl(channel.getAmount()));
        }
        PayReconBatch update = new PayReconBatch();
        update.setInternalCount(payments.size());
        update.setInternalAmount(internalAmount);
        update.setChannelCount(channels.size());
        update.setChannelAmount(channelAmount);
        update.setMatchedCount(matched);
        update.setDiffCount(diffs.size());
        update.setPendingDiffCount(diffs.size());
        batchDao.updateByQuery(update, QueryWrapper.create().where(new QueryColumn("id").eq(batchId)));

        auditService.record("pay", operator.id, operator.name, "退款对账比对", "pay_recon_batch", batchId,
                batch.getBatchNo() + " 内部:" + payments.size() + " 渠道:" + channels.size()
                        + " 一致:" + matched + " 差异:" + diffs.size());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("internalCount", payments.size());
        data.put("channelCount", channels.size());
        data.put("matchedCount", matched);
        data.put("diffCount", diffs.size());
        return data;
    }

    // ==================== 差异处理 ====================

    public PageResult<PayReconItem> itemPage(PageQuery pageQuery, Long batchId, Integer diffType,
                                             Integer handleStatus) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (batchId != null) {
            wrapper.and(new QueryColumn("batch_id").eq(batchId));
        }
        if (diffType != null) {
            wrapper.and(new QueryColumn("diff_type").eq(diffType));
        }
        if (handleStatus != null) {
            wrapper.and(new QueryColumn("handle_status").eq(handleStatus));
        }
        wrapper.and(new QueryColumn("sys005").eq(1));
        wrapper.orderBy(new QueryColumn("id"), true);
        Page<PayReconItem> page = itemDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }

    public List<PayReconItem> exportItems(Long batchId) {
        requireBatch(batchId);
        return itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(batchId))
                .orderBy(new QueryColumn("diff_type"), true)
                .orderBy(new QueryColumn("id"), true)
                .limit(5000));
    }

    /**
     * 差异处理：ignore=忽略(留痕)，supplement=补记(仅"渠道有内部无"可补记内部退款流水)
     */
    @Transactional(rollbackFor = Exception.class)
    public PayReconItem handle(Long itemId, Map<String, Object> body, PayAuthHelper.PayUser operator) {
        PayReconItem item = itemId == null ? null : itemDao.selectOneById(itemId);
        if (item == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "差异明细不存在");
        }
        PayReconBatch batch = requireBatch(item.getBatchId());
        requireOpen(batch);
        if (item.getHandleStatus() != null && item.getHandleStatus() != PayReconItem.HANDLE_PENDING) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该差异已处理，请刷新列表");
        }
        String action = str(body.get("action"));
        String remark = str(body.get("handleRemark"));
        if (remark.isEmpty()) {
            remark = str(body.get("remark"));
        }
        if ("supplement".equals(action)) {
            if (item.getDiffType() == null || item.getDiffType() != PayReconItem.DIFF_CHANNEL_ONLY) {
                throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                        "仅「渠道有内部无」的差异支持补记，其余请忽略");
            }
            supplement(item, remark, operator);
            item.setHandleStatus(PayReconItem.HANDLE_SUPPLEMENT);
        } else if ("ignore".equals(action)) {
            item.setHandleStatus(PayReconItem.HANDLE_IGNORED);
        } else {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择处理方式(补记/忽略)");
        }
        item.setHandleBy(operator.id);
        item.setHandleName(operator.name);
        item.setHandleTime(LocalDateTime.now());
        item.setHandleRemark(remark);
        itemDao.update(item);
        refreshPending(batch);
        auditService.record("pay", operator.id, operator.name,
                "supplement".equals(action) ? "对账差异补记" : "对账差异忽略", "pay_recon_item", item.getId(),
                "批次:" + batch.getBatchNo() + " 订单:" + str(item.getOrderNo())
                        + " 差异:" + PayReconItem.diffTypeText(item.getDiffType()) + " 备注:" + remark);
        return itemDao.selectOneById(item.getId());
    }

    /** 补记：为渠道多出的退款补一笔内部退款流水(资金口径)，课时调整仍需人工 */
    private void supplement(PayReconItem item, String remark, PayAuthHelper.PayUser operator) {
        BigDecimal amount = nvl(item.getChannelAmount());
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "渠道退款金额无效，无法补记");
        }
        String orderNo = normalizeNo(item.getOrderNo());
        PayOrder order = orderNo.isEmpty() ? null : orderDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_no").eq(orderNo))
                .and(new QueryColumn("sys005").eq(1)));
        if (order == null) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                    "未找到订单 " + (orderNo.isEmpty() ? "(渠道未回传订单号)" : orderNo)
                            + "，请先补建订单或改为忽略");
        }
        LocalDateTime now = LocalDateTime.now();
        PayPayment payment = new PayPayment();
        payment.setOrderId(order.getId());
        payment.setOrderNo(order.getOrderNo());
        payment.setDirection(PayPayment.DIRECTION_REFUND);
        payment.setAmount(amount);
        payment.setPayWay(normalizeNo(item.getPayWay()).isEmpty()
                ? str(order.getPayWay()) : item.getPayWay());
        payment.setTradeNo(str(item.getChannelRefundNo()));
        payment.setOperatorId(operator.id);
        payment.setOperatorName(operator.name);
        payment.setStatus(1);
        payment.setRemark("退款对账补记" + (remark.isEmpty() ? "" : "：" + remark));
        payment.setPayTime(now);
        payment.setSys001(now);
        payment.setSys005(1);
        paymentDao.insert(payment);

        Map<String, Object> refundBody = new HashMap<>();
        refundBody.put("channelRefundNo", str(item.getChannelRefundNo()));
        refundBody.put("channelStatus", PayRefund.CHANNEL_SUCCESS);
        refundBody.put("remark", payment.getRemark());
        PayRefund refund = refundService.register(order, payment, refundBody, operator);
        item.setRefundId(refund.getId());
        item.setRefundNo(refund.getRefundNo());
        item.setPaymentId(payment.getId());

        BigDecimal refunded = nvl(order.getRefundAmount()).add(amount);
        PayOrder update = new PayOrder();
        update.setRefundAmount(refunded);
        update.setRefundTime(now);
        if (order.getAmount() != null && refunded.compareTo(order.getAmount()) >= 0) {
            update.setPayStatus(PayOrder.STATUS_REFUNDED);
        }
        orderDao.updateByQuery(update, QueryWrapper.create().where(new QueryColumn("id").eq(order.getId())));
    }

    // ==================== 锁定 / 确认 ====================

    @Transactional(rollbackFor = Exception.class)
    public PayReconBatch lock(Long batchId, PayAuthHelper.PayUser operator) {
        PayReconBatch batch = requireBatch(batchId);
        if (batch.getStatus() == null || batch.getStatus() != PayReconBatch.STATUS_OPEN) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "仅开放状态的批次可以锁定");
        }
        PayReconBatch update = new PayReconBatch();
        update.setStatus(PayReconBatch.STATUS_LOCKED);
        update.setLockBy(operator.id);
        update.setLockName(operator.name);
        update.setLockTime(LocalDateTime.now());
        int rows = batchDao.updateByQuery(update, QueryWrapper.create()
                .where(new QueryColumn("id").eq(batchId))
                .and(new QueryColumn("status").eq(PayReconBatch.STATUS_OPEN)));
        if (rows == 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "批次状态已变化，请刷新后重试");
        }
        auditService.record("pay", operator.id, operator.name, "锁定退款对账批次", "pay_recon_batch", batchId,
                batch.getBatchNo() + " 差异:" + batch.getDiffCount() + " 待处理:" + batch.getPendingDiffCount());
        return batchDao.selectOneById(batchId);
    }

    @Transactional(rollbackFor = Exception.class)
    public PayReconBatch confirm(Long batchId, PayAuthHelper.PayUser operator) {
        PayReconBatch batch = requireBatch(batchId);
        if (batch.getStatus() != null && batch.getStatus() == PayReconBatch.STATUS_CONFIRMED) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该批次已确认");
        }
        Long pending = itemDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(batchId))
                .and(new QueryColumn("handle_status").eq(PayReconItem.HANDLE_PENDING)));
        long pendingCount = pending == null ? 0 : pending;
        if (pendingCount > 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                    "仍有 " + pendingCount + " 条差异未处理，不能确认");
        }
        PayReconBatch update = new PayReconBatch();
        update.setStatus(PayReconBatch.STATUS_CONFIRMED);
        update.setConfirmBy(operator.id);
        update.setConfirmName(operator.name);
        update.setConfirmTime(LocalDateTime.now());
        update.setPendingDiffCount(0);
        int rows = batchDao.updateByQuery(update, QueryWrapper.create()
                .where(new QueryColumn("id").eq(batchId))
                .and(new QueryColumn("status").in(PayReconBatch.STATUS_OPEN, PayReconBatch.STATUS_LOCKED)));
        if (rows == 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "批次状态已变化，请刷新后重试");
        }
        auditService.record("pay", operator.id, operator.name, "确认退款对账批次", "pay_recon_batch", batchId,
                batch.getBatchNo() + " 内部:" + batch.getInternalCount() + "/" + batch.getInternalAmount()
                        + " 渠道:" + batch.getChannelCount() + "/" + batch.getChannelAmount());
        return batchDao.selectOneById(batchId);
    }

    // ==================== 内部工具 ====================

    private void requireOpen(PayReconBatch batch) {
        if (batch.getStatus() == null || batch.getStatus() != PayReconBatch.STATUS_OPEN) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                    "批次" + PayReconBatch.statusText(batch.getStatus()) + "，不能继续操作");
        }
    }

    /** 账期内的内部退款流水 */
    private List<PayPayment> internalPayments(LocalDate start, LocalDate end, String payWay) {
        if (start == null || end == null) {
            return new ArrayList<>();
        }
        QueryWrapper wrapper = QueryWrapper.create()
                .where(new QueryColumn("direction").eq(PayPayment.DIRECTION_REFUND))
                .and(new QueryColumn("status").eq(1))
                .and(new QueryColumn("pay_time").ge(start + " 00:00:00"))
                .and(new QueryColumn("pay_time").le(end + " 23:59:59"));
        if (payWay != null && !payWay.isEmpty()) {
            wrapper.and(new QueryColumn("pay_way").eq(payWay));
        }
        wrapper.orderBy(new QueryColumn("id"), true);
        return paymentDao.selectListByQuery(wrapper);
    }

    private Map<Long, PayRefund> refundMap(List<PayPayment> payments) {
        Map<Long, PayRefund> result = new HashMap<>();
        if (payments.isEmpty()) {
            return result;
        }
        List<Long> ids = new ArrayList<>();
        for (PayPayment payment : payments) {
            if (payment.getId() != null) {
                ids.add(payment.getId());
            }
        }
        if (ids.isEmpty()) {
            return result;
        }
        List<PayRefund> refunds = refundDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("payment_id").in(ids))
                .and(new QueryColumn("sys005").eq(1)));
        for (PayRefund refund : refunds) {
            result.putIfAbsent(refund.getPaymentId(), refund);
        }
        return result;
    }

    /** 按订单号(+金额)在未匹配的渠道明细中找候选 */
    private PayReconChannel findChannel(LinkedHashMap<Long, PayReconChannel> pool, PayPayment payment,
                                        boolean withAmount) {
        String orderNo = normalizeNo(payment.getOrderNo());
        if (orderNo.isEmpty()) {
            return null;
        }
        for (PayReconChannel channel : pool.values()) {
            if (!orderNo.equals(normalizeNo(channel.getOrderNo()))) {
                continue;
            }
            String paymentWay = normalizeNo(payment.getPayWay());
            String channelWay = normalizeNo(channel.getPayWay());
            if (!paymentWay.isEmpty() && !channelWay.isEmpty() && !paymentWay.equals(channelWay)) {
                continue;
            }
            if (withAmount && !sameAmount(payment.getAmount(), channel.getAmount())) {
                continue;
            }
            return channel;
        }
        return null;
    }

    private PayReconItem buildDiff(Long batchId, int diffType, PayPayment payment, PayRefund refund,
                                   PayReconChannel channel) {
        PayReconItem item = new PayReconItem();
        item.setBatchId(batchId);
        item.setDiffType(diffType);
        item.setHandleStatus(PayReconItem.HANDLE_PENDING);
        if (payment != null) {
            item.setPaymentId(payment.getId());
            item.setOrderNo(normalizeNo(payment.getOrderNo()));
            item.setPayWay(normalizeNo(payment.getPayWay()));
            item.setInternalAmount(nvl(payment.getAmount()));
        }
        if (refund != null) {
            item.setRefundId(refund.getId());
            item.setRefundNo(str(refund.getRefundNo()));
            if (item.getPayWay() == null || item.getPayWay().isEmpty()) {
                item.setPayWay(normalizeNo(refund.getPayWay()));
            }
        }
        if (channel != null) {
            item.setChannelRefundNo(normalizeNo(channel.getChannelRefundNo()));
            item.setChannelAmount(nvl(channel.getAmount()));
            item.setChannelStatus(channel.getStatus());
            if (item.getOrderNo() == null || item.getOrderNo().isEmpty()) {
                item.setOrderNo(normalizeNo(channel.getOrderNo()));
            }
            if (item.getPayWay() == null || item.getPayWay().isEmpty()) {
                item.setPayWay(normalizeNo(channel.getPayWay()));
            }
        }
        item.setInternalAmount(nvl(item.getInternalAmount()));
        item.setChannelAmount(nvl(item.getChannelAmount()));
        item.setDiffAmount(item.getInternalAmount().subtract(item.getChannelAmount()));
        item.setRemark(diffType == PayReconItem.DIFF_INTERNAL_ONLY ? "内部已退款但渠道无记录"
                : diffType == PayReconItem.DIFF_CHANNEL_ONLY ? "渠道已退款但内部无流水"
                : "内部与渠道退款金额不一致");
        return item;
    }

    /** 导入后刷新渠道侧统计(内部侧只有建批次时统计过，比对时会重算) */
    private void refreshChannelStats(PayReconBatch batch) {
        List<PayReconChannel> channels = channelDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(batch.getId())));
        BigDecimal amount = BigDecimal.ZERO;
        for (PayReconChannel channel : channels) {
            amount = amount.add(nvl(channel.getAmount()));
        }
        PayReconBatch update = new PayReconBatch();
        update.setChannelCount(channels.size());
        update.setChannelAmount(amount);
        batchDao.updateByQuery(update, QueryWrapper.create().where(new QueryColumn("id").eq(batch.getId())));
    }

    private void refreshPending(PayReconBatch batch) {
        Long pending = itemDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(batch.getId()))
                .and(new QueryColumn("handle_status").eq(PayReconItem.HANDLE_PENDING)));
        Long total = itemDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("batch_id").eq(batch.getId())));
        PayReconBatch update = new PayReconBatch();
        update.setDiffCount(total == null ? 0 : total.intValue());
        update.setPendingDiffCount(pending == null ? 0 : pending.intValue());
        batchDao.updateByQuery(update, QueryWrapper.create().where(new QueryColumn("id").eq(batch.getId())));
    }

    private PayReconChannel buildChannel(Long batchId, Object channelRefundNo, Object orderNo, Object amount,
                                         Object payWay, Object status, Object refundTime, Object remark,
                                         String defaultPayWay) {
        BigDecimal value = toDecimal(amount);
        if (value == null || value.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        String no = str(channelRefundNo);
        String order = str(orderNo);
        if (no.isEmpty() && order.isEmpty()) {
            return null;
        }
        PayReconChannel channel = new PayReconChannel();
        channel.setBatchId(batchId);
        channel.setChannelRefundNo(no);
        channel.setOrderNo(order);
        channel.setAmount(value);
        String way = str(payWay);
        channel.setPayWay(way.isEmpty() ? defaultPayWay : way);
        channel.setStatus(toChannelStatus(status));
        channel.setRefundTime(toDateTime(refundTime));
        channel.setRemark(str(remark));
        return channel;
    }

    /** 渠道退款状态归一：支持数字/中文常见写法 */
    private Integer toChannelStatus(Object value) {
        String text = str(value);
        if (text.isEmpty()) {
            return PayRefund.CHANNEL_SUCCESS;
        }
        if ("成功".equals(text) || "已退款".equals(text) || "退款成功".equals(text)
                || "success".equalsIgnoreCase(text) || "refunded".equalsIgnoreCase(text)) {
            return PayRefund.CHANNEL_SUCCESS;
        }
        if ("处理中".equals(text) || "退款中".equals(text) || "processing".equalsIgnoreCase(text)) {
            return PayRefund.CHANNEL_PROCESSING;
        }
        if ("失败".equals(text) || "退款失败".equals(text) || "failed".equalsIgnoreCase(text)) {
            return PayRefund.CHANNEL_FAILED;
        }
        if ("待处理".equals(text) || "pending".equalsIgnoreCase(text)) {
            return PayRefund.CHANNEL_PENDING;
        }
        try {
            return Integer.parseInt(text);
        } catch (Exception e) {
            return PayRefund.CHANNEL_SUCCESS;
        }
    }

    private String nextBatchNo() {
        String prefix = "RC" + LocalDateTime.now().format(TS);
        return prefix + String.format("%03d", ThreadLocalRandom.current().nextInt(100, 1000));
    }

    private LocalDate parseDate(Object value) {
        String text = str(value);
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text.length() > 10 ? text.substring(0, 10) : text);
        } catch (Exception e) {
            return null;
        }
    }

    private LocalDateTime toDateTime(Object value) {
        String text = str(value);
        if (text.isEmpty()) {
            return null;
        }
        try {
            String normalized = text.replace('T', ' ');
            if (normalized.length() == 10) {
                normalized = normalized + " 00:00:00";
            }
            if (normalized.length() > 19) {
                normalized = normalized.substring(0, 19);
            }
            return LocalDateTime.parse(normalized, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            log.warn("渠道退款时间解析失败: {}", text);
            return null;
        }
    }

    private BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            String text = String.valueOf(value).replace(",", "").replace("￥", "").trim();
            return text.isEmpty() ? null : new BigDecimal(text);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean sameAmount(BigDecimal first, BigDecimal second) {
        return nvl(first).compareTo(nvl(second)) == 0;
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String normalizeNo(String value) {
        return value == null ? "" : value.trim();
    }

    private String cell(String[] cells, int index) {
        if (index >= cells.length || cells[index] == null) {
            return "";
        }
        String text = cells[index].trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            text = text.substring(1, text.length() - 1).replace("\"\"", "\"").trim();
        }
        return text;
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }
}
