package com.aladdin.system.pay.controller;

import com.aladdin.system.pay.service.PayAfdianService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 爱发电支付回调(不登录，通过回调 token 校验来源)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/afdian")
public class PayAfdianController {

    private final PayAfdianService afdianService;

    public PayAfdianController(PayAfdianService afdianService) {
        this.afdianService = afdianService;
    }

    @PostMapping("/notify")
    public Map<String, Object> notify(@RequestBody(required = false) String body,
                                      @RequestParam(required = false) String token,
                                      @RequestHeader(value = "X-Pay-Token", required = false) String headerToken) {
        String actual = token == null || token.isEmpty() ? headerToken : token;
        return afdianService.notify(body == null ? "" : body, actual);
    }
}
