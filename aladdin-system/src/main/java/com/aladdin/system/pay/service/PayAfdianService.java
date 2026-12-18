package com.aladdin.system.pay.service;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.pay.dao.PayAfdianOrderDao;
import com.aladdin.system.pay.dao.PayConfigDao;
import com.aladdin.system.pay.dao.PayOrderDao;
import com.aladdin.system.pay.entity.PayAfdianOrder;
import com.aladdin.system.pay.entity.PayConfig;
import com.aladdin.system.pay.entity.PayOrder;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.http.HttpRequest;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 统一收费中心-爱发电对接
 * OpenAPI: POST https://afdian.com/api/open/query-order
 * 签名: md5(token + "params" + params + "ts" + ts + "user_id" + userId)
 * 回调: 爱发电以 JSON 推送订单，可通过 URL 上的 token 校验来源。
 *
 * @author cles
 * @date 2026/12/17
 */
@Service
public class PayAfdianService {

    private static final Logger log = LoggerFactory.getLogger(PayAfdianService.class);
    private static final String API_URL = "https://afdian.com/api/open/query-order";
    private static final Pattern CODE_PATTERN = Pattern.compile("(\\d{4})");

    public static final String KEY_USER_ID = "afdian_user_id";
    public static final String KEY_TOKEN = "afdian_token";
    public static final String KEY_PAGE_URL = "afdian_page_url";
    public static final String KEY_NOTIFY_TOKEN = "afdian_notify_token";

    private final PayConfigDao configDao;
    private final PayAfdianOrderDao afdianDao;
    private final PayOrderDao orderDao;
    private final PayOrderService orderService;
    private final EduAuditService auditService;

    public PayAfdianService(PayConfigDao configDao, PayAfdianOrderDao afdianDao,
                            PayOrderDao orderDao, PayOrderService orderService,
                            EduAuditService auditService) {
        this.configDao = configDao;
        this.afdianDao = afdianDao;
        this.orderDao = orderDao;
        this.orderService = orderService;
        this.auditService = auditService;
    }

    // ==================== 配置 ====================

    public Map<String, String> config() {
        Map<String, String> data = new LinkedHashMap<>();
        data.put(KEY_USER_ID, "");
        data.put(KEY_TOKEN, "");
        data.put(KEY_PAGE_URL, "");
        data.put(KEY_NOTIFY_TOKEN, "");
        List<PayConfig> list = configDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("config_key").in(KEY_USER_ID, KEY_TOKEN, KEY_PAGE_URL, KEY_NOTIFY_TOKEN)));
        list.forEach(c -> data.put(c.getConfigKey(), c.getConfigValue()));
        return data;
    }

    public String configValue(String key) {
        PayConfig config = configDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("config_key").eq(key)));
        return config == null || config.getConfigValue() == null ? "" : config.getConfigValue();
    }

    public void saveConfig(Map<String, Object> body, PayAuthHelper.PayUser operator) {
        for (String key : List.of(KEY_USER_ID, KEY_TOKEN, KEY_PAGE_URL, KEY_NOTIFY_TOKEN)) {
            if (!body.containsKey(key)) {
                continue;
            }
            String value = body.get(key) == null ? "" : String.valueOf(body.get(key)).trim();
            PayConfig config = configDao.selectOneByQuery(QueryWrapper.create()
                    .where(new QueryColumn("config_key").eq(key)));
            if (config == null) {
                config = new PayConfig();
                config.setConfigKey(key);
                config.setConfigValue(value);
                config.setRemark(remarkOf(key));
                config.setSys001(LocalDateTime.now());
                config.setSys005(1);
                configDao.insert(config);
            } else {
                config.setConfigValue(value);
                configDao.update(config);
            }
        }
        auditService.record("pay", operator.id, operator.name, "保存爱发电配置", "pay_config", null,
                "更新爱发电对接参数");
    }

    private String remarkOf(String key) {
        switch (key) {
            case KEY_USER_ID:
                return "爱发电用户ID";
            case KEY_TOKEN:
                return "爱发电开发者Token";
            case KEY_PAGE_URL:
                return "爱发电赞助页链接";
            default:
                return "回调校验Token";
        }
    }

    // ==================== 订单同步/回调 ====================

    /** 从爱发电拉取订单并尝试自动匹配(最多5页) */
    public Map<String, Object> sync(PayAuthHelper.PayUser operator) {
        String userId = configValue(KEY_USER_ID);
        String token = configValue(KEY_TOKEN);
        if (userId.isEmpty() || token.isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                    "请先配置爱发电 user_id 与 token");
        }
        int fetched = 0;
        int matched = 0;
        int page = 1;
        int totalPage = 1;
        while (page <= totalPage && page <= 5) {
            JSONObject result = queryOrder(userId, token, page);
            JSONObject data = result.getJSONObject("data");
            if (data == null) {
                break;
            }
            JSONArray list = data.getJSONArray("list");
            if (list != null) {
                for (int i = 0; i < list.size(); i++) {
                    JSONObject item = list.getJSONObject(i);
                    PayAfdianOrder saved = saveAfdianOrder(item);
                    fetched++;
                    if (saved != null && tryMatch(saved)) {
                        matched++;
                    }
                }
            }
            Integer total = data.getInteger("total_page");
            totalPage = total == null ? 1 : total;
            page++;
        }
        auditService.record("pay", operator.id, operator.name, "同步爱发电订单", "pay_afdian", null,
                "拉取:" + fetched + " 自动匹配:" + matched);
        Map<String, Object> data = new HashMap<>();
        data.put("fetched", fetched);
        data.put("matched", matched);
        return data;
    }

    /** 爱发电回调：校验来源、归档订单并自动匹配付款码 */
    public Map<String, Object> notify(String rawBody, String token) {
        String notifyToken = configValue(KEY_NOTIFY_TOKEN);
        if (!notifyToken.isEmpty() && !notifyToken.equals(token)) {
            log.warn("爱发电回调token校验失败");
            return response(403, "token invalid");
        }
        PayAfdianOrder saved = null;
        try {
            JSONObject body = JSON.parseObject(rawBody);
            JSONObject data = body == null ? null : body.getJSONObject("data");
            JSONObject order = data == null ? null : data.getJSONObject("order");
            if (order != null) {
                saved = saveAfdianOrder(order);
            }
        } catch (Exception e) {
            log.warn("解析爱发电回调失败: {}", e.getMessage());
            return response(500, "parse failed");
        }
        boolean matched = saved != null && tryMatch(saved);
        return response(200, matched ? "matched" : "ok");
    }

    private Map<String, Object> response(int code, String message) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ec", code);
        data.put("em", message);
        return data;
    }

    private JSONObject queryOrder(String userId, String token, int page) {
        JSONObject paramsObj = new JSONObject();
        paramsObj.put("page", page);
        String params = paramsObj.toJSONString();
        long ts = System.currentTimeMillis() / 1000;
        String sign = DigestUtil.md5Hex(token + "params" + params + "ts" + ts + "user_id" + userId);
        JSONObject body = new JSONObject();
        body.put("user_id", userId);
        body.put("params", params);
        body.put("ts", ts);
        body.put("sign", sign);
        String response = HttpRequest.post(API_URL)
                .header("Content-Type", "application/json")
                .body(body.toJSONString())
                .timeout(15000)
                .execute().body();
        JSONObject result = JSON.parseObject(response);
        if (result == null) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "爱发电接口无响应");
        }
        Integer ec = result.getInteger("ec");
        if (ec != null && ec != 200) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                    "爱发电接口异常:" + result.getString("em"));
        }
        return result;
    }

    /** 归档爱发电订单(按 out_trade_no 幂等) */
    private PayAfdianOrder saveAfdianOrder(JSONObject order) {
        String afdianNo = firstNonEmpty(order.getString("out_trade_no"), order.getString("order_no"));
        if (afdianNo == null) {
            return null;
        }
        BigDecimal amount = decimal(firstNonEmpty(order.getString("show_amount"),
                order.getString("total_amount"), "0"));
        Integer status = order.getInteger("status");
        LocalDateTime paidTime = null;
        Object createTimeObj = order.get("create_time");
        long createTime = createTimeObj == null ? 0 : Long.parseLong(String.valueOf(createTimeObj));
        if (createTime > 0) {
            paidTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(createTime), ZoneId.systemDefault());
        }
        PayAfdianOrder exists = afdianDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("afdian_no").eq(afdianNo)));
        PayAfdianOrder item = exists == null ? new PayAfdianOrder() : exists;
        item.setAfdianNo(afdianNo);
        item.setBuyerId(firstNonEmpty(order.getString("user_id"), ""));
        item.setPlanTitle(firstNonEmpty(order.getString("plan_title"), order.getString("product_name"), ""));
        item.setRemark(firstNonEmpty(order.getString("remark"), ""));
        item.setAmount(amount);
        item.setStatus(status);
        item.setPaidTime(paidTime);
        item.setRawJson(order.toJSONString());
        if (exists == null) {
            item.setMatchStatus(PayAfdianOrder.MATCH_UNMATCHED);
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            afdianDao.insert(item);
        } else {
            if (item.getMatchStatus() == null) {
                item.setMatchStatus(PayAfdianOrder.MATCH_UNMATCHED);
            }
            afdianDao.update(item);
        }
        return item;
    }

    /** 按付款备注中的4位数字匹配未支付的爱发电订单并自动确认收款 */
    private boolean tryMatch(PayAfdianOrder afdianOrder) {
        if (afdianOrder == null || afdianOrder.getStatus() == null || afdianOrder.getStatus() != 2) {
            return false;
        }
        if (afdianOrder.getMatchStatus() != null && afdianOrder.getMatchStatus() == PayAfdianOrder.MATCH_MATCHED) {
            return false;
        }
        String code = extractCode(afdianOrder.getRemark());
        if (code == null) {
            return false;
        }
        BigDecimal amount = afdianOrder.getAmount() == null ? BigDecimal.ZERO : afdianOrder.getAmount();
        List<PayOrder> candidates = orderDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("pay_way").eq("afdian"))
                .and(new QueryColumn("pay_code").eq(code))
                .and(new QueryColumn("amount").eq(amount))
                .and(new QueryColumn("pay_status").in(PayOrder.STATUS_PENDING, PayOrder.STATUS_CONFIRM))
                .orderBy(new QueryColumn("id"), false)
                .limit(5));
        LocalDate limitDate = LocalDate.now().minusDays(7);
        for (PayOrder order : candidates) {
            if (order.getPayCodeDate() != null && order.getPayCodeDate().isBefore(limitDate)) {
                continue;
            }
            try {
                Map<String, Object> body = new HashMap<>();
                body.put("payWay", "afdian");
                body.put("tradeNo", afdianOrder.getAfdianNo());
                body.put("remark", "爱发电自动匹配(付款码:" + code + ")");
                orderService.confirmInternal(order.getId(), body, null, "爱发电回调", true);
                afdianOrder.setMatchStatus(PayAfdianOrder.MATCH_MATCHED);
                afdianOrder.setOrderId(order.getId());
                afdianDao.update(afdianOrder);
                log.info("爱发电订单 {} 自动匹配收费订单 {}", afdianOrder.getAfdianNo(), order.getOrderNo());
                return true;
            } catch (Exception e) {
                log.warn("爱发电订单自动匹配失败: {}", e.getMessage());
            }
        }
        return false;
    }

    /** 手动绑定：将爱发电已支付记录匹配到指定收费订单并确认收款 */
    @Transactional(rollbackFor = Exception.class)
    public void bind(Long afdianId, Long orderId, PayAuthHelper.PayUser operator) {
        PayAfdianOrder afdianOrder = afdianDao.selectOneById(afdianId);
        if (afdianOrder == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "爱发电订单不存在");
        }
        if (afdianOrder.getStatus() == null || afdianOrder.getStatus() != 2) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该爱发电订单未支付");
        }
        if (afdianOrder.getMatchStatus() != null && afdianOrder.getMatchStatus() == PayAfdianOrder.MATCH_MATCHED) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该爱发电订单已匹配");
        }
        PayOrder order = orderService.requireOrder(orderId);
        if (!"afdian".equals(order.getPayWay())) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该收费订单不是爱发电支付方式");
        }
        Map<String, Object> body = new HashMap<>();
        body.put("payWay", "afdian");
        body.put("tradeNo", afdianOrder.getAfdianNo());
        body.put("remark", "爱发电手动匹配，爱发电金额:" + afdianOrder.getAmount()
                + (afdianOrder.getRemark() == null ? "" : " 备注:" + afdianOrder.getRemark()));
        orderService.confirmInternal(orderId, body, operator.id, operator.name, true);
        afdianOrder.setMatchStatus(PayAfdianOrder.MATCH_MATCHED);
        afdianOrder.setOrderId(orderId);
        afdianDao.update(afdianOrder);
    }

    public void ignore(Long afdianId, PayAuthHelper.PayUser operator) {
        PayAfdianOrder afdianOrder = afdianDao.selectOneById(afdianId);
        if (afdianOrder == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "爱发电订单不存在");
        }
        afdianOrder.setMatchStatus(PayAfdianOrder.MATCH_IGNORED);
        afdianDao.update(afdianOrder);
        auditService.record("pay", operator.id, operator.name, "忽略爱发电订单", "pay_afdian",
                afdianId, afdianOrder.getAfdianNo());
    }

    public PageResult<PayAfdianOrder> page(PageQuery pageQuery, Integer matchStatus) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (matchStatus != null) {
            wrapper.and(new QueryColumn("match_status").eq(matchStatus));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PayAfdianOrder> page = afdianDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }

    private String extractCode(String remark) {
        if (remark == null || remark.isEmpty()) {
            return null;
        }
        Matcher matcher = CODE_PATTERN.matcher(remark);
        return matcher.find() ? matcher.group(1) : null;
    }

    private BigDecimal decimal(String value) {
        try {
            return new BigDecimal(value);
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    private String firstNonEmpty(String... values) {
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value;
            }
        }
        return null;
    }
}
