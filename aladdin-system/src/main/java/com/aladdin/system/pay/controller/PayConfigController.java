package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.pay.entity.PayAfdianOrder;
import com.aladdin.system.pay.service.PayAfdianService;
import com.aladdin.system.pay.service.PayAuthHelper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 统一收费中心-支付配置(爱发电对接、订单归档与手动匹配)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/config")
public class PayConfigController {

    private final PayAfdianService afdianService;
    private final PayAuthHelper auth;

    public PayConfigController(PayAfdianService afdianService, PayAuthHelper auth) {
        this.afdianService = afdianService;
        this.auth = auth;
    }

    @GetMapping("/afdian")
    public R<Map<String, String>> afdianConfig() {
        auth.require(PayAuthHelper.CONFIG_MANAGE);
        return R.ok(afdianService.config());
    }

    @PostMapping("/afdian")
    public R<Void> saveAfdianConfig(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.CONFIG_MANAGE);
        afdianService.saveConfig(body, auth.current());
        return R.ok();
    }

    @GetMapping("/afdian/orders")
    public R<PageResult<PayAfdianOrder>> afdianOrders(PageQuery pageQuery,
                                                      @RequestParam(required = false) Integer matchStatus) {
        auth.require(PayAuthHelper.CONFIG_MANAGE);
        return R.ok(afdianService.page(pageQuery, matchStatus));
    }

    @PostMapping("/afdian/sync")
    public R<Map<String, Object>> sync() {
        auth.require(PayAuthHelper.CONFIG_MANAGE);
        return R.ok("同步完成", afdianService.sync(auth.current()));
    }

    @PostMapping("/afdian/bind")
    public R<Void> bind(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.CONFIG_MANAGE);
        Long afdianId = toLong(body.get("afdianId"));
        Long orderId = toLong(body.get("orderId"));
        if (afdianId == null || orderId == null) {
            return R.fail("请选择爱发电订单与收费订单");
        }
        afdianService.bind(afdianId, orderId, auth.current());
        return R.ok();
    }

    @PostMapping("/afdian/ignore/{id}")
    public R<Void> ignore(@PathVariable Long id) {
        auth.require(PayAuthHelper.CONFIG_MANAGE);
        afdianService.ignore(id, auth.current());
        return R.ok();
    }

    private Long toLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
