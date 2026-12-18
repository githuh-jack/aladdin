package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.system.pay.entity.PayOrder;
import com.aladdin.system.pay.service.PayAfdianService;
import com.aladdin.system.pay.service.PayAuthHelper;
import com.aladdin.system.pay.service.PayOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统一收费中心-我的付款(用户自助)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/my")
public class PayMyController {

    private final PayOrderService orderService;
    private final PayAfdianService afdianService;
    private final PayAuthHelper auth;

    public PayMyController(PayOrderService orderService, PayAfdianService afdianService,
                           PayAuthHelper auth) {
        this.orderService = orderService;
        this.afdianService = afdianService;
        this.auth = auth;
    }

    @GetMapping("/orders")
    public R<List<PayOrder>> orders() {
        PayAuthHelper.PayUser user = auth.currentTrUser();
        return R.ok(orderService.myOrders(user.id));
    }

    @PostMapping("/create")
    public R<PayOrder> create(@RequestBody Map<String, Object> body) {
        PayAuthHelper.PayUser user = auth.currentTrUser();
        return R.ok("付款单创建成功", orderService.createByUser(body, user));
    }

    @PostMapping("/paid/{id}")
    public R<PayOrder> paid(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        PayAuthHelper.PayUser user = auth.currentTrUser();
        String remark = body == null || body.get("payerRemark") == null
                ? null : String.valueOf(body.get("payerRemark"));
        return R.ok("已提交，等待管理员核实收款", orderService.userMarkPaid(id, remark, user));
    }

    @PostMapping("/cancel/{id}")
    public R<PayOrder> cancel(@PathVariable Long id) {
        PayAuthHelper.PayUser user = auth.currentTrUser();
        return R.ok("订单已取消", orderService.cancel(id, "用户取消", user, true));
    }

    /** 付款方式可用性(爱发电赞助页链接由后台配置) */
    @GetMapping("/payment-info")
    public R<Map<String, Object>> paymentInfo() {
        auth.currentTrUser();
        Map<String, Object> data = new LinkedHashMap<>();
        String pageUrl = afdianService.configValue(PayAfdianService.KEY_PAGE_URL);
        data.put("afdianPageUrl", pageUrl);
        data.put("afdianEnabled", !pageUrl.isEmpty());
        data.put("payWays", List.of(
                Map.of("value", "user_code", "label", "付款码转账(备注4位数字)"),
                Map.of("value", "afdian", "label", "爱发电支付")));
        return R.ok(data);
    }
}
