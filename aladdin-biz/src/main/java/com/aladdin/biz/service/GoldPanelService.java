package com.aladdin.biz.service;

import com.aladdin.biz.dao.GoldDailyDao;
import com.aladdin.biz.dao.GoldFlowDao;
import com.aladdin.biz.dao.GoldSettingDao;
import com.aladdin.biz.dao.GoldTradeDao;
import com.aladdin.biz.entity.GoldDaily;
import com.aladdin.biz.entity.GoldFlow;
import com.aladdin.biz.entity.GoldPrice;
import com.aladdin.biz.entity.GoldSetting;
import com.aladdin.biz.entity.GoldTrade;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 黄金投资预测：设置、历史投入、每日回放、收益预测
 *
 * @author cles
 * @date 2026/11/23
 */
@Slf4j
@Service
public class GoldPanelService {

    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final int SCALE = 4;
    private static final int RATE_SCALE = 8;

    @Autowired
    private GoldSettingDao settingDao;
    @Autowired
    private GoldFlowDao flowDao;
    @Autowired
    private GoldTradeDao tradeDao;
    @Autowired
    private GoldDailyDao dailyDao;
    @Autowired
    private GoldPriceService priceService;

    /** 读取设置，不存在则初始化默认值 */
    public GoldSetting getSetting(Long userId) {
        GoldSetting setting = settingDao.selectOneByQuery(
                QueryWrapper.create().where(new QueryColumn("user_id").eq(userId)));
        if (setting != null) {
            LocalDate earliest = priceService.earliestDate();
            if (setting.getStartDate() == null
                    || (earliest != null && setting.getStartDate().isBefore(earliest))) {
                setting.setStartDate(earliest != null ? earliest : LocalDate.now());
                setting.setSys002(LocalDateTime.now());
                settingDao.update(setting);
            }
            return setting;
        }
        setting = new GoldSetting();
        setting.setUserId(userId);
        setting.setBuyMode("GRAM");
        setting.setUnitAmount(new BigDecimal("50"));
        setting.setGramAmount(new BigDecimal("0.05"));
        setting.setDailyAmount(new BigDecimal("50"));
        LocalDate earliest = priceService.earliestDate();
        setting.setStartDate(earliest != null ? earliest : LocalDate.now());
        setting.setInitialCapital(ZERO);
        setting.setFeeRate(ZERO);
        setting.setExpectedAnnualRate(new BigDecimal("0.08"));
        setting.setHorizonDays(365);
        setting.setAutoDeposit(true);
        setting.setSys001(LocalDateTime.now());
        setting.setSys005(1);
        settingDao.insert(setting);
        return setting;
    }

    @Transactional(rollbackFor = Exception.class)
    public GoldSetting saveSetting(Long userId, Map<String, Object> body) {
        GoldSetting setting = getSetting(userId);
        if (body.get("buyMode") != null) {
            String mode = String.valueOf(body.get("buyMode")).toUpperCase();
            if (!"GRAM".equals(mode) && !"UNIT".equals(mode)) {
                throw new BusinessException(GlobalErrorCode.FAIL, "买入方式只能是 GRAM 或 UNIT");
            }
            setting.setBuyMode(mode);
        }
        setting.setUnitAmount(positive(body.get("unitAmount"), setting.getUnitAmount()));
        setting.setGramAmount(positive(body.get("gramAmount"), setting.getGramAmount()));
        setting.setDailyAmount(positive(body.get("dailyAmount"), setting.getDailyAmount()));
        setting.setInitialCapital(nonNegative(body.get("initialCapital"), setting.getInitialCapital()));
        setting.setFeeRate(nonNegative(body.get("feeRate"), setting.getFeeRate()));
        setting.setExpectedAnnualRate(nonNegative(body.get("expectedAnnualRate"), setting.getExpectedAnnualRate()));
        if (body.get("horizonDays") != null) {
            setting.setHorizonDays(Math.max(1, Integer.parseInt(String.valueOf(body.get("horizonDays")))));
        }
        if (body.get("autoDeposit") != null) {
            setting.setAutoDeposit(Boolean.parseBoolean(String.valueOf(body.get("autoDeposit"))));
        }
        if (body.get("startDate") != null && !String.valueOf(body.get("startDate")).trim().isEmpty()) {
            setting.setStartDate(LocalDate.parse(String.valueOf(body.get("startDate")).trim()));
        } else if (setting.getStartDate() == null) {
            LocalDate earliest = priceService.earliestDate();
            setting.setStartDate(earliest != null ? earliest : LocalDate.now());
        }
        setting.setSys002(LocalDateTime.now());
        settingDao.update(setting);
        replay(userId);
        return setting;
    }

    /** 今日按指定方式买入：追加今日投入并重新回放 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> buyToday(Long userId, String buyMode) {
        String mode = buyMode == null ? null : buyMode.toUpperCase();
        if (!"GRAM".equals(mode) && !"UNIT".equals(mode)) {
            throw new BusinessException(GlobalErrorCode.FAIL, "请选择按克数买入或按份数买入");
        }
        GoldSetting setting = getSetting(userId);
        BigDecimal price;
        try {
            Map<String, Object> quote = priceService.latestQuote();
            price = new BigDecimal(String.valueOf(quote.get("price")));
        } catch (Exception e) {
            GoldPrice latest = priceService.latestDaily();
            if (latest == null) {
                throw new BusinessException(GlobalErrorCode.FAIL, "暂无行情，请先同步上金所行情");
            }
            price = latest.getClosePrice();
        }
        LocalDate today = LocalDate.now();
        ensureTodayPrice(today, price);

        BigDecimal amount = "GRAM".equals(mode)
                ? setting.getGramAmount().multiply(price).setScale(2, RoundingMode.HALF_UP)
                : setting.getUnitAmount();
        GoldFlow flow = flowDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .where(new QueryColumn("flow_date").eq(today)));
        if (flow == null) {
            flow = new GoldFlow();
            flow.setUserId(userId);
            flow.setFlowDate(today);
            flow.setAmount(amount);
            flow.setMemo("今日买入（" + ("GRAM".equals(mode) ? "按克数" : "按份数") + "）");
            flow.setSys001(LocalDateTime.now());
            flow.setSys005(1);
            flowDao.insert(flow);
        } else {
            flow.setAmount(flow.getAmount().add(amount));
            flow.setMemo("今日买入（" + ("GRAM".equals(mode) ? "按克数" : "按份数") + "）");
            flow.setSys002(LocalDateTime.now());
            flowDao.update(flow);
        }
        setting.setBuyMode(mode);
        setting.setSys002(LocalDateTime.now());
        settingDao.update(setting);
        replay(userId);
        return buildOverview(userId);
    }

    public List<GoldFlow> listFlows(Long userId, int limit) {
        return flowDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .orderBy(new QueryColumn("flow_date").desc())
                .limit(limit));
    }

    @Transactional(rollbackFor = Exception.class)
    public GoldFlow saveFlow(Long userId, Long id, Map<String, Object> body) {
        if (body.get("flowDate") == null) {
            throw new BusinessException(GlobalErrorCode.FAIL, "请选择投入日期");
        }
        LocalDate date = LocalDate.parse(String.valueOf(body.get("flowDate")).trim());
        BigDecimal amount = nonNegative(body.get("amount"), ZERO);
        String memo = body.get("memo") == null ? "" : String.valueOf(body.get("memo"));
        GoldFlow flow;
        if (id == null) {
            flow = flowDao.selectOneByQuery(QueryWrapper.create()
                    .where(new QueryColumn("user_id").eq(userId))
                    .where(new QueryColumn("flow_date").eq(date)));
            if (flow == null) {
                flow = new GoldFlow();
                flow.setUserId(userId);
                flow.setFlowDate(date);
                flow.setSys001(LocalDateTime.now());
                flow.setSys005(1);
            }
        } else {
            flow = flowDao.selectOneById(id);
            if (flow == null || !userId.equals(flow.getUserId())) {
                throw new BusinessException(GlobalErrorCode.FAIL, "投资记录不存在");
            }
            flow.setFlowDate(date);
        }
        flow.setAmount(amount);
        flow.setMemo(memo);
        flow.setSys002(LocalDateTime.now());
        if (flow.getId() == null) {
            flowDao.insert(flow);
        } else {
            flowDao.update(flow);
        }
        replay(userId);
        return flow;
    }

    /** 删除历史投入等价于当天投入置 0，避免自动投入日被重新生成 */
    @Transactional(rollbackFor = Exception.class)
    public void clearFlow(Long userId, Long id) {
        GoldFlow flow = flowDao.selectOneById(id);
        if (flow == null || !userId.equals(flow.getUserId())) {
            throw new BusinessException(GlobalErrorCode.FAIL, "投资记录不存在");
        }
        flow.setAmount(ZERO);
        flow.setMemo("跳过该日");
        flow.setSys002(LocalDateTime.now());
        flowDao.update(flow);
        replay(userId);
    }

    /** 实际交易流水：手动买入 + 卖出，不含每日定投模拟流水 */
    public List<GoldTrade> listManualTrades(Long userId) {
        List<GoldTrade> list = tradeDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .where(new QueryColumn("source").in("MANUAL", "SELL"))
                .orderBy(new QueryColumn("trade_date").desc())
                .orderBy(new QueryColumn("id").desc()));
        list.forEach(t -> t.setTradeType("SELL".equals(t.getSource()) ? "SELL" : "BUY"));
        return list;
    }

    /** 当前实际持仓克数（手动买入 - 卖出） */
    public BigDecimal actualHoldingGrams(Long userId) {
        BigDecimal grams = ZERO;
        for (GoldTrade t : listManualTrades(userId)) {
            if ("SELL".equals(t.getTradeType())) {
                grams = grams.subtract(t.getGrams() == null ? ZERO : t.getGrams());
            } else {
                grams = grams.add(t.getGrams() == null ? ZERO : t.getGrams());
            }
        }
        return grams.max(ZERO).setScale(SCALE, RoundingMode.HALF_UP);
    }

    /**
     * 卖出黄金：校验持仓克数，按当日收盘价（或指定价）生成卖出流水
     */
    @Transactional(rollbackFor = Exception.class)
    public GoldTrade sellGold(Long userId, Map<String, Object> body) {
        if (body.get("tradeDate") == null || String.valueOf(body.get("tradeDate")).trim().isEmpty()) {
            throw new BusinessException(GlobalErrorCode.FAIL, "请选择卖出日期");
        }
        LocalDate tradeDate = LocalDate.parse(String.valueOf(body.get("tradeDate")).trim());
        BigDecimal grams = positive(body.get("grams"), null);
        if (grams == null) {
            throw new BusinessException(GlobalErrorCode.FAIL, "请输入卖出克数");
        }
        BigDecimal holdings = actualHoldingGrams(userId);
        if (grams.compareTo(holdings) > 0) {
            throw new BusinessException(GlobalErrorCode.FAIL,
                    "卖出克数超过当前持仓（" + holdings.stripTrailingZeros().toPlainString() + " 克）");
        }
        String channel = body.get("channel") == null ? "FUND"
                : String.valueOf(body.get("channel")).trim().toUpperCase();
        if (!"FUND".equals(channel) && !"BANK".equals(channel)) {
            throw new BusinessException(GlobalErrorCode.FAIL, "卖出方式只能是基金或银行");
        }
        BigDecimal price = positive(body.get("price"), null);
        if (price == null) {
            GoldPrice closeRow = priceService.priceOnOrBefore(tradeDate);
            if (closeRow == null || closeRow.getClosePrice() == null || closeRow.getClosePrice().signum() <= 0) {
                throw new BusinessException(GlobalErrorCode.FAIL, "所选日期暂无行情收盘价，请手动填写成交价");
            }
            price = closeRow.getClosePrice();
        }
        BigDecimal amount = grams.multiply(price).setScale(2, RoundingMode.HALF_UP);
        BigDecimal fee = nonNegative(body.get("fee"), ZERO);
        GoldTrade trade = new GoldTrade();
        trade.setUserId(userId);
        trade.setTradeDate(tradeDate);
        trade.setChannel(channel);
        trade.setBuyMode("GRAM");
        trade.setPrice(price);
        trade.setGrams(grams.setScale(SCALE, RoundingMode.HALF_UP));
        trade.setAmount(amount);
        trade.setUnits(ZERO);
        trade.setFee(fee);
        trade.setSource("SELL");
        trade.setNote(body.get("note") == null ? "卖出黄金" : String.valueOf(body.get("note")));
        trade.setTradeType("SELL");
        trade.setSys001(LocalDateTime.now());
        trade.setSys005(1);
        tradeDao.insert(trade);
        return trade;
    }

    @Transactional(rollbackFor = Exception.class)
    public GoldTrade saveManualTrade(Long userId, Long id, Map<String, Object> body) {
        if (body.get("tradeDate") == null || String.valueOf(body.get("tradeDate")).trim().isEmpty()) {
            throw new BusinessException(GlobalErrorCode.FAIL, "请选择买入日期");
        }
        LocalDate tradeDate = LocalDate.parse(String.valueOf(body.get("tradeDate")).trim());
        String channel = body.get("channel") == null ? "FUND"
                : String.valueOf(body.get("channel")).trim().toUpperCase();
        if (!"FUND".equals(channel) && !"BANK".equals(channel)) {
            throw new BusinessException(GlobalErrorCode.FAIL, "买入方式只能是基金或银行");
        }
        String mode = body.get("mode") == null ? "AMOUNT" : String.valueOf(body.get("mode")).trim().toUpperCase();
        if (!"AMOUNT".equals(mode) && !"GRAM".equals(mode)) {
            throw new BusinessException(GlobalErrorCode.FAIL, "成交方式不正确");
        }
        BigDecimal price;
        BigDecimal amount;
        BigDecimal grams;
        if ("BANK".equals(channel)) {
            // 银行买入：直接录入金额与克数，成交价按金额/克数折算
            BigDecimal inputAmount = positive(body.get("amount"), null);
            if (inputAmount == null) {
                throw new BusinessException(GlobalErrorCode.FAIL, "请输入买入金额");
            }
            BigDecimal inputGrams = positive(body.get("grams"), null);
            if (inputGrams == null) {
                throw new BusinessException(GlobalErrorCode.FAIL, "请输入买入克数");
            }
            amount = inputAmount.setScale(2, RoundingMode.HALF_UP);
            grams = inputGrams.setScale(SCALE, RoundingMode.HALF_UP);
            price = amount.divide(grams, 2, RoundingMode.HALF_UP);
        } else {
            // 基金买入：成交价统一按所选日期当日（或之前最近交易日）收盘价确定
            GoldPrice closeRow = priceService.priceOnOrBefore(tradeDate);
            if (closeRow == null || closeRow.getClosePrice() == null || closeRow.getClosePrice().signum() <= 0) {
                throw new BusinessException(GlobalErrorCode.FAIL, "所选日期暂无行情收盘价，无法确定成交价");
            }
            price = closeRow.getClosePrice();
            if ("AMOUNT".equals(mode)) {
                BigDecimal inputAmount = positive(body.get("amount"), null);
                if (inputAmount == null) {
                    throw new BusinessException(GlobalErrorCode.FAIL, "请输入买入金额");
                }
                amount = inputAmount.setScale(2, RoundingMode.HALF_UP);
                grams = amount.divide(price, SCALE, RoundingMode.HALF_UP);
            } else {
                grams = positive(body.get("grams"), null);
                if (grams == null) {
                    throw new BusinessException(GlobalErrorCode.FAIL, "请输入买入克数");
                }
                amount = grams.multiply(price).setScale(2, RoundingMode.HALF_UP);
            }
        }
        BigDecimal fee = nonNegative(body.get("fee"), ZERO);
        String note = body.get("note") == null ? "" : String.valueOf(body.get("note"));

        GoldTrade trade;
        if (id == null) {
            trade = new GoldTrade();
            trade.setUserId(userId);
            trade.setSource("MANUAL");
            trade.setUnits(ZERO);
            trade.setSys001(LocalDateTime.now());
            trade.setSys005(1);
        } else {
            trade = tradeDao.selectOneById(id);
            if (trade == null || !userId.equals(trade.getUserId()) || !"MANUAL".equals(trade.getSource())) {
                throw new BusinessException(GlobalErrorCode.FAIL, "买入记录不存在");
            }
        }
        trade.setChannel(channel);
        trade.setBuyMode(mode);
        trade.setTradeType("BUY");
        trade.setTradeDate(tradeDate);
        trade.setPrice(price);
        trade.setGrams(grams);
        trade.setAmount(amount);
        trade.setFee(fee);
        trade.setNote(note);
        trade.setSys002(LocalDateTime.now());
        if (trade.getId() == null) {
            tradeDao.insert(trade);
        } else {
            tradeDao.update(trade);
        }
        return trade;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteManualTrade(Long userId, Long id) {
        GoldTrade trade = tradeDao.selectOneById(id);
        if (trade == null || !userId.equals(trade.getUserId())
                || (!"MANUAL".equals(trade.getSource()) && !"SELL".equals(trade.getSource()))) {
            throw new BusinessException(GlobalErrorCode.FAIL, "交易记录不存在");
        }
        tradeDao.deleteById(id);
    }

    /** 按历史行情回放整个投资过程，重建买入流水与每日快照 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> replay(Long userId) {
        GoldSetting setting = getSetting(userId);
        LocalDate start = setting.getStartDate();
        LocalDate earliest = priceService.earliestDate();
        if (start == null) {
            start = earliest != null ? earliest : LocalDate.now();
        }
        if (earliest != null && start.isBefore(earliest)) {
            start = earliest;
        }
        List<GoldPrice> prices = priceService.listPrices(start, null);
        dailyDao.deleteAllByUser(userId);
        tradeDao.deleteAutoByUser(userId);
        if (prices.isEmpty()) {
            return buildEmptyReplayResult("暂无行情数据，请先同步上金所行情");
        }

        // 自动投入：为缺失的历史交易日补一笔默认投入，并按当前每日投入刷新自动流水金额
        List<GoldFlow> allFlows = flowDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId)));
        Map<LocalDate, GoldFlow> flowMap = allFlows.stream()
                .collect(Collectors.toMap(GoldFlow::getFlowDate, f -> f, (a, b) -> a));
        if (Boolean.TRUE.equals(setting.getAutoDeposit())) {
            BigDecimal dailyAmount = setting.getDailyAmount();
            List<GoldFlow> seeds = new ArrayList<>();
            List<GoldFlow> amountUpdates = new ArrayList<>();
            for (GoldPrice p : prices) {
                if (p.getTradeDate().isBefore(start)) {
                    continue;
                }
                GoldFlow existing = flowMap.get(p.getTradeDate());
                if (existing == null) {
                    GoldFlow f = new GoldFlow();
                    f.setUserId(userId);
                    f.setFlowDate(p.getTradeDate());
                    f.setAmount(dailyAmount);
                    f.setMemo("每日自动投入");
                    f.setSys001(LocalDateTime.now());
                    f.setSys005(1);
                    seeds.add(f);
                    flowMap.put(f.getFlowDate(), f);
                } else if (isAutoFlow(existing)
                        && (existing.getAmount() == null || existing.getAmount().compareTo(dailyAmount) != 0)) {
                    existing.setAmount(dailyAmount);
                    existing.setSys002(LocalDateTime.now());
                    amountUpdates.add(existing);
                }
            }
            if (!seeds.isEmpty()) {
                flowDao.insertBatch(seeds);
            }
            for (GoldFlow f : amountUpdates) {
                flowDao.update(f);
            }
        }

        BigDecimal cash = setting.getInitialCapital();
        BigDecimal totalInvested = setting.getInitialCapital();
        BigDecimal grams = ZERO;
        BigDecimal cumulativeBuy = ZERO;
        LocalDateTime now = LocalDateTime.now();

        List<GoldTrade> trades = new ArrayList<>();
        List<GoldDaily> dailies = new ArrayList<>();

        for (GoldPrice p : prices) {
            BigDecimal price = p.getClosePrice();
            if (price == null || price.signum() <= 0) {
                continue;
            }
            GoldFlow flow = flowMap.get(p.getTradeDate());
            BigDecimal deposit = flow == null ? ZERO : flow.getAmount();
            if (deposit.signum() > 0) {
                cash = cash.add(deposit);
                totalInvested = totalInvested.add(deposit);
            }

            BigDecimal buyAmount = ZERO;
            BigDecimal buyGrams = ZERO;
            BigDecimal buyUnits = ZERO;
            if (cash.signum() > 0) {
                if ("UNIT".equals(setting.getBuyMode())) {
                    buyAmount = cash.min(setting.getUnitAmount());
                    buyUnits = buyAmount.divide(setting.getUnitAmount(), SCALE, RoundingMode.DOWN);
                    buyGrams = buyAmount.divide(price, SCALE, RoundingMode.DOWN);
                } else {
                    BigDecimal maxGrams = cash.divide(price, SCALE, RoundingMode.DOWN);
                    buyGrams = maxGrams.min(setting.getGramAmount());
                    buyAmount = buyGrams.multiply(price).setScale(2, RoundingMode.HALF_UP);
                    buyUnits = buyAmount.divide(setting.getUnitAmount(), SCALE, RoundingMode.DOWN);
                }
            }
            if (buyAmount.signum() > 0) {
                BigDecimal fee = buyAmount.multiply(setting.getFeeRate()).setScale(2, RoundingMode.HALF_UP);
                if (buyAmount.add(fee).compareTo(cash) > 0) {
                    buyAmount = cash.subtract(fee).max(ZERO);
                    buyGrams = buyAmount.divide(price, SCALE, RoundingMode.DOWN);
                    buyUnits = buyAmount.divide(setting.getUnitAmount(), SCALE, RoundingMode.DOWN);
                    fee = buyAmount.multiply(setting.getFeeRate()).setScale(2, RoundingMode.HALF_UP);
                }
                cash = cash.subtract(buyAmount).subtract(fee);
                grams = grams.add(buyGrams);
                cumulativeBuy = cumulativeBuy.add(buyAmount);

                GoldTrade trade = new GoldTrade();
                trade.setUserId(userId);
                trade.setTradeDate(p.getTradeDate());
                trade.setBuyMode(setting.getBuyMode());
                trade.setPrice(price);
                trade.setGrams(buyGrams);
                trade.setAmount(buyAmount);
                trade.setUnits(buyUnits);
                trade.setFee(fee);
                trade.setSource("AUTO");
                trade.setNote("每日自动买入");
                trade.setSys001(now);
                trade.setSys005(1);
                trades.add(trade);
            }

            BigDecimal marketValue = grams.multiply(price).setScale(2, RoundingMode.HALF_UP);
            BigDecimal equity = cash.add(marketValue).setScale(2, RoundingMode.HALF_UP);
            BigDecimal profit = equity.subtract(totalInvested).setScale(2, RoundingMode.HALF_UP);
            BigDecimal profitRate = totalInvested.signum() > 0
                    ? profit.divide(totalInvested, RATE_SCALE, RoundingMode.HALF_UP)
                    : ZERO;

            GoldDaily daily = new GoldDaily();
            daily.setUserId(userId);
            daily.setTradeDate(p.getTradeDate());
            daily.setPrice(price);
            daily.setDeposit(deposit);
            daily.setBuyAmount(buyAmount);
            daily.setGrams(buyGrams);
            daily.setCumulativeGrams(grams.setScale(SCALE, RoundingMode.HALF_UP));
            daily.setCumulativeInvested(totalInvested.setScale(2, RoundingMode.HALF_UP));
            daily.setMarketValue(marketValue);
            daily.setEquity(equity);
            daily.setProfit(profit);
            daily.setProfitRate(profitRate);
            daily.setSys001(now);
            daily.setSys005(1);
            dailies.add(daily);
        }

        if (!trades.isEmpty()) {
            tradeDao.insertBatch(trades);
        }
        if (!dailies.isEmpty()) {
            dailyDao.insertBatch(dailies);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("days", dailies.size());
        result.put("trades", trades.size());
        result.put("cumulativeGrams", grams.setScale(SCALE, RoundingMode.HALF_UP));
        result.put("totalInvested", totalInvested.setScale(2, RoundingMode.HALF_UP));
        result.put("cash", cash.setScale(2, RoundingMode.HALF_UP));
        result.put("cumulativeBuy", cumulativeBuy.setScale(2, RoundingMode.HALF_UP));
        return result;
    }

    /** 首页概览 */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> overview(Long userId) {
        ensureReplay(userId);
        return buildOverview(userId);
    }

    private void ensureReplay(Long userId) {
        GoldPrice latestPrice = priceService.latestDaily();
        GoldDaily last = dailyDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .orderBy(new QueryColumn("trade_date").desc())
                .limit(1));
        if (latestPrice == null) {
            return;
        }
        boolean stale = last == null || last.getTradeDate().isBefore(latestPrice.getTradeDate());
        if (!stale) {
            // 每日投入参数变化后，自动投入流水金额不一致时重算
            GoldSetting setting = getSetting(userId);
            List<GoldFlow> flows = flowDao.selectListByQuery(QueryWrapper.create()
                    .where(new QueryColumn("user_id").eq(userId)));
            BigDecimal dailyAmount = setting.getDailyAmount();
            stale = Boolean.TRUE.equals(setting.getAutoDeposit()) && flows.stream()
                    .anyMatch(f -> isAutoFlow(f) && (f.getAmount() == null || dailyAmount == null
                            || f.getAmount().compareTo(dailyAmount) != 0));
        }
        if (stale) {
            replay(userId);
        }
    }

    private Map<String, Object> buildOverview(Long userId) {
        GoldSetting setting = getSetting(userId);
        GoldDaily last = dailyDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .orderBy(new QueryColumn("trade_date").desc())
                .limit(1));

        Map<String, Object> latest = new LinkedHashMap<>();
        BigDecimal livePrice;
        String quoteTime = "";
        boolean stale = true;
        try {
            Map<String, Object> quote = priceService.latestQuote();
            livePrice = new BigDecimal(String.valueOf(quote.get("price")));
            quoteTime = String.valueOf(quote.get("quoteTime") == null ? "" : quote.get("quoteTime"));
            stale = Boolean.TRUE.equals(quote.get("stale"));
        } catch (Exception e) {
            GoldPrice p = priceService.latestDaily();
            livePrice = p == null ? ZERO : p.getClosePrice();
            quoteTime = p == null ? "" : p.getTradeDate().toString();
        }
        latest.put("price", livePrice);
        latest.put("quoteTime", quoteTime);
        latest.put("stale", stale);

        List<GoldFlow> flows = flowDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId)));
        LocalDate startDate = setting.getStartDate();
        BigDecimal flowTotal = flows.stream()
                .filter(f -> startDate == null || !f.getFlowDate().isBefore(startDate))
                .map(GoldFlow::getAmount)
                .reduce(ZERO, BigDecimal::add);
        int investDays = (int) flows.stream()
                .filter(f -> startDate == null || !f.getFlowDate().isBefore(startDate))
                .filter(f -> f.getAmount() != null && f.getAmount().signum() > 0)
                .count();
        BigDecimal totalInvested = setting.getInitialCapital().add(flowTotal)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal grams;
        BigDecimal cash;
        BigDecimal avgCost;
        if (last != null) {
            grams = last.getCumulativeGrams();
            cash = last.getEquity().subtract(last.getMarketValue());
            avgCost = grams.signum() > 0
                    ? totalInvested.subtract(cash).divide(grams, 2, RoundingMode.HALF_UP)
                    : ZERO;
        } else {
            grams = ZERO;
            cash = setting.getInitialCapital();
            avgCost = ZERO;
        }
        BigDecimal marketValue = grams.multiply(livePrice).setScale(2, RoundingMode.HALF_UP);
        BigDecimal equity = cash.add(marketValue).setScale(2, RoundingMode.HALF_UP);
        BigDecimal expectedProfit = equity.subtract(totalInvested).setScale(2, RoundingMode.HALF_UP);
        BigDecimal expectedReturn = totalInvested.signum() > 0
                ? expectedProfit.divide(totalInvested, RATE_SCALE, RoundingMode.HALF_UP)
                : ZERO;

        // 实际交易：手动买入与卖出流水，卖出回收净额冲减持仓成本
        List<GoldTrade> manualTrades = listManualTrades(userId);
        BigDecimal actualBought = ZERO;
        BigDecimal actualBuyFee = ZERO;
        BigDecimal actualSold = ZERO;
        BigDecimal actualSellFee = ZERO;
        BigDecimal actualGrams = ZERO;
        for (GoldTrade t : manualTrades) {
            if ("SELL".equals(t.getTradeType())) {
                actualSold = actualSold.add(t.getAmount() == null ? ZERO : t.getAmount());
                actualSellFee = actualSellFee.add(t.getFee() == null ? ZERO : t.getFee());
                actualGrams = actualGrams.subtract(t.getGrams() == null ? ZERO : t.getGrams());
            } else {
                actualBought = actualBought.add(t.getAmount() == null ? ZERO : t.getAmount());
                actualBuyFee = actualBuyFee.add(t.getFee() == null ? ZERO : t.getFee());
                actualGrams = actualGrams.add(t.getGrams() == null ? ZERO : t.getGrams());
            }
        }
        actualGrams = actualGrams.max(ZERO);
        BigDecimal actualCost = actualBought.add(actualBuyFee);
        BigDecimal actualInvested = actualCost.subtract(actualSold).add(actualSellFee);
        BigDecimal actualValue = actualGrams.multiply(livePrice).setScale(2, RoundingMode.HALF_UP);
        BigDecimal actualProfit = actualValue.subtract(actualInvested).setScale(2, RoundingMode.HALF_UP);
        BigDecimal actualReturn = actualCost.signum() > 0
                ? actualProfit.divide(actualCost, RATE_SCALE, RoundingMode.HALF_UP)
                : ZERO;
        BigDecimal actualAvgCost = actualGrams.signum() > 0
                ? actualInvested.max(ZERO).divide(actualGrams, 2, RoundingMode.HALF_UP)
                : ZERO;

        int horizonDays = setting.getHorizonDays() == null ? 365 : setting.getHorizonDays();
        double annual = setting.getExpectedAnnualRate() == null ? 0.08 : setting.getExpectedAnnualRate().doubleValue();
        BigDecimal projectedPrice = BigDecimal.valueOf(
                livePrice.doubleValue() * Math.pow(1 + annual, horizonDays / 365.0))
                .setScale(2, RoundingMode.HALF_UP);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("expectedInvested", totalInvested);
        summary.put("expectedValue", equity);
        summary.put("expectedProfit", expectedProfit);
        summary.put("expectedReturn", expectedReturn);
        summary.put("expectedGrams", grams);
        summary.put("expectedAvgCost", avgCost);
        summary.put("expectedCash", cash.setScale(2, RoundingMode.HALF_UP));
        summary.put("investDays", investDays);
        summary.put("projectedPrice", projectedPrice);
        summary.put("horizonDays", horizonDays);
        summary.put("expectedAnnualRate", setting.getExpectedAnnualRate());
        summary.put("buyMode", setting.getBuyMode());
        summary.put("actualInvested", actualInvested.setScale(2, RoundingMode.HALF_UP));
        summary.put("actualValue", actualValue);
        summary.put("actualProfit", actualProfit);
        summary.put("actualReturn", actualReturn);
        summary.put("actualGrams", actualGrams.setScale(SCALE, RoundingMode.HALF_UP));
        summary.put("actualAvgCost", actualAvgCost);
        summary.put("actualBought", actualBought.setScale(2, RoundingMode.HALF_UP));
        summary.put("actualSold", actualSold.setScale(2, RoundingMode.HALF_UP));

        return assemble(userId, setting, latest, summary, flows, manualTrades);
    }

    private Map<String, Object> assemble(Long userId, GoldSetting setting, Map<String, Object> latest,
                                         Map<String, Object> summary, List<GoldFlow> flows,
                                         List<GoldTrade> manualTrades) {
        GoldPrice latestPrice = priceService.latestDaily();
        LocalDate today = latestPrice == null ? LocalDate.now() : latestPrice.getTradeDate();
        BigDecimal price = latestPrice == null
                ? new BigDecimal(String.valueOf(latest.get("price")))
                : latestPrice.getClosePrice();

        List<GoldTrade> todayTrades = tradeDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .where(new QueryColumn("source").eq("AUTO"))
                .where(new QueryColumn("trade_date").eq(today)));

        Map<String, Object> todayMap = new LinkedHashMap<>();
        todayMap.put("date", today.toString());
        todayMap.put("price", price);
        todayMap.put("activeMode", setting.getBuyMode());
        List<Map<String, Object>> modes = new ArrayList<>();
        modes.add(modeStat("GRAM", "按克数买入", todayTrades, setting, price));
        modes.add(modeStat("UNIT", "按份数买入", todayTrades, setting, price));
        todayMap.put("modes", modes);

        int trendLimit = 730;
        List<GoldPrice> all = priceService.listPrices(
                setting.getStartDate() == null ? null : setting.getStartDate(), null);
        if (all.size() > trendLimit) {
            all = all.subList(all.size() - trendLimit, all.size());
        }
        List<String> dates = all.stream().map(p -> p.getTradeDate().toString()).collect(Collectors.toList());
        List<BigDecimal> closes = all.stream().map(GoldPrice::getClosePrice).collect(Collectors.toList());
        List<Map<String, Object>> buys = new ArrayList<>();
        for (GoldTrade t : manualTrades) {
            Map<String, Object> b = new LinkedHashMap<>();
            if ("SELL".equals(t.getTradeType())) {
                continue;
            }
            b.put("date", t.getTradeDate().toString());
            b.put("price", t.getPrice());
            b.put("grams", t.getGrams());
            b.put("amount", t.getAmount());
            buys.add(b);
        }
        Map<String, Object> trend = new LinkedHashMap<>();
        List<GoldDaily> allDailies = dailyDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .orderBy(new QueryColumn("trade_date"), true));
        Map<LocalDate, BigDecimal> profitChangeMap = new HashMap<>();
        BigDecimal prevCumulative = null;
        for (GoldDaily daily : allDailies) {
            BigDecimal cumulative = daily.getProfit() == null ? ZERO : daily.getProfit();
            BigDecimal change = prevCumulative == null ? cumulative : cumulative.subtract(prevCumulative);
            profitChangeMap.put(daily.getTradeDate(), change.setScale(2, RoundingMode.HALF_UP));
            prevCumulative = cumulative;
        }
        List<BigDecimal> profits = all.stream()
                .map(p -> profitChangeMap.getOrDefault(p.getTradeDate(), ZERO))
                .collect(Collectors.toList());
        trend.put("dates", dates);
        trend.put("closes", closes);
        trend.put("buys", buys);
        trend.put("profits", profits);

        List<Map<String, Object>> flowList = flows.stream()
                .sorted(Comparator.comparing(GoldFlow::getFlowDate).reversed())
                .limit(5000)
                .map(f -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", f.getId());
                    m.put("flowDate", f.getFlowDate().toString());
                    m.put("amount", f.getAmount());
                    m.put("memo", f.getMemo());
                    return m;
                }).collect(Collectors.toList());

        List<Map<String, Object>> tradeList = manualTrades.stream().map(t -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("tradeDate", t.getTradeDate().toString());
            m.put("buyMode", t.getBuyMode());
            m.put("price", t.getPrice());
            m.put("grams", t.getGrams());
            m.put("amount", t.getAmount());
            m.put("units", t.getUnits());
            m.put("fee", t.getFee());
            m.put("note", t.getNote());
            m.put("tradeType", t.getTradeType());
            return m;
        }).collect(Collectors.toList());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("latest", latest);
        result.put("setting", setting);
        result.put("summary", summary);
        result.put("today", todayMap);
        result.put("trend", trend);
        result.put("flows", flowList);
        result.put("trades", tradeList);
        return result;
    }

    private Map<String, Object> modeStat(String mode, String label, List<GoldTrade> todayTrades,
                                         GoldSetting setting, BigDecimal price) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("buyMode", mode);
        m.put("label", label);
        BigDecimal actualGrams = ZERO;
        BigDecimal actualAmount = ZERO;
        BigDecimal actualUnits = ZERO;
        for (GoldTrade t : todayTrades) {
            if (mode.equals(t.getBuyMode())) {
                actualGrams = actualGrams.add(t.getGrams());
                actualAmount = actualAmount.add(t.getAmount());
                actualUnits = actualUnits.add(t.getUnits());
            }
        }
        boolean bought = actualAmount.signum() > 0;
        if (!bought) {
            if ("UNIT".equals(mode)) {
                actualAmount = setting.getUnitAmount();
                actualUnits = BigDecimal.ONE;
                actualGrams = price.signum() > 0
                        ? actualAmount.divide(price, SCALE, RoundingMode.DOWN) : ZERO;
            } else {
                actualGrams = setting.getGramAmount();
                actualAmount = actualGrams.multiply(price).setScale(2, RoundingMode.HALF_UP);
                actualUnits = actualAmount.divide(setting.getUnitAmount(), SCALE, RoundingMode.DOWN);
            }
        }
        m.put("bought", bought);
        m.put("grams", actualGrams.setScale(SCALE, RoundingMode.HALF_UP));
        m.put("amount", actualAmount.setScale(2, RoundingMode.HALF_UP));
        m.put("units", actualUnits.setScale(SCALE, RoundingMode.HALF_UP));
        m.put("gramAvgPrice", actualGrams.signum() > 0
                ? actualAmount.divide(actualGrams, 2, RoundingMode.HALF_UP) : price);
        m.put("unitAvgPrice", actualUnits.signum() > 0
                ? actualAmount.divide(actualUnits, 2, RoundingMode.HALF_UP) : setting.getUnitAmount());
        return m;
    }

    private void ensureTodayPrice(LocalDate today, BigDecimal price) {
        GoldPrice existing = priceService.latestDaily();
        if (existing != null && today.equals(existing.getTradeDate())) {
            return;
        }
        List<GoldPrice> same = priceService.listPrices(today, today);
        if (!same.isEmpty()) {
            return;
        }
        GoldPrice p = new GoldPrice();
        p.setTradeDate(today);
        p.setClosePrice(price);
        p.setOpenPrice(price);
        p.setLowPrice(price);
        p.setHighPrice(price);
        p.setSource("MANUAL");
        p.setSys001(LocalDateTime.now());
        p.setSys005(1);
        priceService.savePrice(p);
    }

    private Map<String, Object> buildEmptyReplayResult(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("days", 0);
        m.put("message", message);
        return m;
    }

    /** 是否为每日自动投入生成的流水（金额随每日投入参数联动） */
    private boolean isAutoFlow(GoldFlow flow) {
        return flow.getMemo() != null && flow.getMemo().startsWith("每日自动投入");
    }

    private BigDecimal positive(Object value, BigDecimal fallback) {
        BigDecimal v = decimal(value);
        return v == null || v.signum() <= 0 ? fallback : v;
    }

    private BigDecimal nonNegative(Object value, BigDecimal fallback) {
        BigDecimal v = decimal(value);
        return v == null || v.signum() < 0 ? (v == null ? fallback : ZERO) : v;
    }

    private BigDecimal decimal(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
