package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.pay.entity.PayReconBatch;
import com.aladdin.system.pay.entity.PayReconItem;
import com.aladdin.system.pay.entity.PayRefund;
import com.aladdin.system.pay.service.PayAuthHelper;
import com.aladdin.system.pay.service.PayReconService;
import com.aladdin.system.pay.service.PayRefundService;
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
import java.util.List;
import java.util.Map;

/**
 * 统一收费中心-退款对账(批次/渠道导入/比对/差异处理/锁定确认)
 *
 * @author cles
 * @date 2026/12/24
 */
@RestController
@RequestMapping("/pay/recon")
public class PayReconController {

    private final PayReconService reconService;
    private final PayRefundService refundService;
    private final PayAuthHelper auth;

    public PayReconController(PayReconService reconService, PayRefundService refundService,
                              PayAuthHelper auth) {
        this.reconService = reconService;
        this.refundService = refundService;
        this.auth = auth;
    }

    // ==================== 批次 ====================

    @GetMapping("/batch/page")
    public R<PageResult<PayReconBatch>> batchPage(PageQuery pageQuery,
                                                  @RequestParam(required = false) Integer status,
                                                  @RequestParam(required = false) String payWay,
                                                  @RequestParam(required = false) String startDate,
                                                  @RequestParam(required = false) String endDate) {
        auth.require(PayAuthHelper.RECON_VIEW);
        return R.ok(reconService.page(pageQuery, status, payWay, startDate, endDate));
    }

    @GetMapping("/batch/detail/{id}")
    public R<Map<String, Object>> batchDetail(@PathVariable Long id) {
        auth.require(PayAuthHelper.RECON_VIEW);
        return R.ok(reconService.detail(id));
    }

    @PostMapping("/batch/create")
    public R<PayReconBatch> createBatch(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.RECON_MANAGE);
        return R.ok("对账批次创建成功", reconService.create(body, auth.current()));
    }

    @PostMapping("/batch/import")
    public R<Map<String, Object>> importChannel(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.RECON_MANAGE);
        Long batchId = toLong(body.get("batchId"));
        if (batchId == null) {
            return R.fail("请选择对账批次");
        }
        return R.ok("渠道退款明细导入完成", reconService.importChannel(batchId, body, auth.current()));
    }

    @PostMapping("/batch/compare/{id}")
    public R<Map<String, Object>> compare(@PathVariable Long id) {
        auth.require(PayAuthHelper.RECON_MANAGE);
        return R.ok("对账比对完成", reconService.compare(id, auth.current()));
    }

    @PostMapping("/batch/lock/{id}")
    public R<PayReconBatch> lock(@PathVariable Long id) {
        auth.require(PayAuthHelper.RECON_MANAGE);
        return R.ok("对账批次已锁定", reconService.lock(id, auth.current()));
    }

    @PostMapping("/batch/confirm/{id}")
    public R<PayReconBatch> confirm(@PathVariable Long id) {
        auth.require(PayAuthHelper.RECON_MANAGE);
        return R.ok("对账批次已确认", reconService.confirm(id, auth.current()));
    }

    // ==================== 差异 ====================

    @GetMapping("/item/page")
    public R<PageResult<PayReconItem>> itemPage(PageQuery pageQuery,
                                                @RequestParam(required = false) Long batchId,
                                                @RequestParam(required = false) Integer diffType,
                                                @RequestParam(required = false) Integer handleStatus) {
        auth.require(PayAuthHelper.RECON_VIEW);
        return R.ok(reconService.itemPage(pageQuery, batchId, diffType, handleStatus));
    }

    @PostMapping("/item/handle")
    public R<PayReconItem> handle(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.RECON_MANAGE);
        Long id = toLong(body.get("id"));
        if (id == null) {
            return R.fail("请选择差异明细");
        }
        return R.ok("差异处理完成", reconService.handle(id, body, auth.current()));
    }

    // ==================== 退款单 ====================

    @GetMapping("/refund/page")
    public R<PageResult<PayRefund>> refundPage(PageQuery pageQuery,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) String payWay,
                                              @RequestParam(required = false) Integer channelStatus,
                                              @RequestParam(required = false) String startDate,
                                              @RequestParam(required = false) String endDate) {
        auth.require(PayAuthHelper.RECON_VIEW);
        return R.ok(refundService.page(pageQuery, keyword, payWay, channelStatus, startDate, endDate));
    }

    /** 人工登记渠道退款单号/渠道退款状态(无退款接口的渠道) */
    @PostMapping("/refund/channel")
    public R<PayRefund> updateChannel(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.RECON_MANAGE);
        Long id = toLong(body.get("id"));
        if (id == null) {
            return R.fail("请选择退款单");
        }
        return R.ok("渠道退款信息已更新", refundService.updateChannel(id, body, auth.current()));
    }

    // ==================== 导出 ====================

    /** 导出批次差异清单 CSV */
    @GetMapping("/batch/export/{id}")
    public void export(@PathVariable Long id, HttpServletResponse response) throws IOException {
        auth.require(PayAuthHelper.RECON_VIEW);
        PayReconBatch batch = reconService.requireBatch(id);
        List<PayReconItem> items = reconService.exportItems(id);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=pay_recon_" + batch.getBatchNo() + ".csv");
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("差异类型,订单号,退款单号,渠道退款单号,退款方式,内部金额,渠道金额,差异金额,处理状态,处理人,处理时间,处理备注");
        for (PayReconItem item : items) {
            writer.println(String.join(",",
                    csv(PayReconItem.diffTypeText(item.getDiffType())),
                    csv(item.getOrderNo()),
                    csv(item.getRefundNo()),
                    csv(item.getChannelRefundNo()),
                    csv(item.getPayWay()),
                    money(item.getInternalAmount()),
                    money(item.getChannelAmount()),
                    money(item.getDiffAmount()),
                    csv(PayReconItem.handleStatusText(item.getHandleStatus())),
                    csv(item.getHandleName()),
                    csv(item.getHandleTime() == null ? "" : item.getHandleTime().toString().replace('T', ' ')),
                    csv(item.getHandleRemark())));
        }
        writer.flush();
    }

    private Long toLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private String money(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, BigDecimal.ROUND_HALF_UP).toPlainString();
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
