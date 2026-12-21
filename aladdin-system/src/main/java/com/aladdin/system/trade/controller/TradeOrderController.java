package com.aladdin.system.trade.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.support.SysUserHelper;
import com.aladdin.system.trade.dao.TradeCustomerDao;
import com.aladdin.system.trade.dao.TradeFlowDao;
import com.aladdin.system.trade.dao.TradeGoodsDao;
import com.aladdin.system.trade.dao.TradeOrderDao;
import com.aladdin.system.trade.dao.TradeStockLogDao;
import com.aladdin.system.trade.entity.TradeCustomer;
import com.aladdin.system.trade.entity.TradeFlow;
import com.aladdin.system.trade.entity.TradeGoods;
import com.aladdin.system.trade.entity.TradeOrder;
import com.aladdin.system.trade.entity.TradeStockLog;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 网上交易-交易订单
 * 状态流转：待支付(0) -> 待发货(1) -> 已发货(2) -> 已完成(3)；待支付可取消(4)；已支付可退款(5)
 *
 * @author cles
 * @date 2026/12/01
 */
@RestController
@RequestMapping("/trade/order")
public class TradeOrderController {

    private final TradeOrderDao orderDao;
    private final TradeGoodsDao goodsDao;
    private final TradeCustomerDao customerDao;
    private final TradeFlowDao flowDao;
    private final TradeStockLogDao stockLogDao;
    private final SysUserHelper userHelper;

    public TradeOrderController(TradeOrderDao orderDao, TradeGoodsDao goodsDao, TradeCustomerDao customerDao,
                                TradeFlowDao flowDao, TradeStockLogDao stockLogDao, SysUserHelper userHelper) {
        this.orderDao = orderDao;
        this.goodsDao = goodsDao;
        this.customerDao = customerDao;
        this.flowDao = flowDao;
        this.stockLogDao = stockLogDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<TradeOrder>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("order_no").like(keyword)
                    .or(new QueryColumn("customer_name").like(keyword))
                    .or(new QueryColumn("goods_name").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<TradeOrder> page = orderDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<TradeOrder> detail(@PathVariable Long id) {
        TradeOrder order = orderDao.selectOneById(id);
        return order == null ? R.fail("订单不存在") : R.ok(order);
    }

    /**
     * 下单：校验买家与商品，扣减库存并生成待支付订单
     */
    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    public R<Void> create(@RequestBody Map<String, Object> body) {
        Long customerId = longValue(body.get("customerId"));
        Long goodsId = longValue(body.get("goodsId"));
        int quantity;
        try {
            quantity = body.get("quantity") == null ? 1 : Integer.parseInt(body.get("quantity").toString());
        } catch (NumberFormatException e) {
            return R.fail("购买数量格式不正确");
        }
        if (customerId == null || goodsId == null) {
            return R.fail("请选择买家和商品");
        }
        if (quantity <= 0 || quantity > 999) {
            return R.fail("购买数量需在1-999之间");
        }
        TradeCustomer customer = customerDao.selectOneById(customerId);
        if (customer == null || customer.getStatus() == null || customer.getStatus() != 1) {
            return R.fail("买家不存在或已停用");
        }
        TradeGoods goods = goodsDao.selectOneById(goodsId);
        if (goods == null || goods.getStatus() == null || goods.getStatus() != 1) {
            return R.fail("商品不存在或已下架");
        }
        int stock = goods.getStock() == null ? 0 : goods.getStock();
        if (stock < quantity) {
            return R.fail("商品库存不足");
        }
        String address = strValue(body.get("address"));
        if (address.isBlank()) {
            address = customer.getAddress() == null ? "" : customer.getAddress();
        }
        if (address.isBlank()) {
            return R.fail("请填写收货地址");
        }

        BigDecimal price = goods.getPrice() == null ? BigDecimal.ZERO : goods.getPrice();
        BigDecimal totalAmount = price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);

        TradeOrder order = new TradeOrder();
        order.setOrderNo(genNo());
        order.setCustomerId(customer.getId());
        order.setCustomerName(customer.getName());
        String phone = strValue(body.get("phone"));
        order.setPhone(phone.isBlank() ? customer.getPhone() : phone);
        order.setAddress(address);
        order.setGoodsId(goods.getId());
        order.setGoodsName(goods.getName());
        order.setCategoryName(goods.getCategoryName());
        order.setPrice(price);
        order.setQuantity(quantity);
        order.setTotalAmount(totalAmount);
        order.setStatus(0);
        order.setRemark(strValue(body.get("remark")));
        order.setSys001(LocalDateTime.now());
        order.setSys005(1);

        if (goodsDao.deductStock(goods.getId(), quantity) == 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "商品库存不足");
        }
        TradeGoods updatedGoods = goodsDao.selectOneById(goodsId);
        int afterStock = updatedGoods == null ? stock - quantity : updatedGoods.getStock();
        writeStockLog(goods, stock, afterStock, "下单扣减", order.getOrderNo(), "订单占用库存");

        orderDao.insert(order);
        return R.ok();
    }

    /**
     * 支付：待支付 -> 待发货，记录支付流水并累计买家消费
     */
    @PostMapping("/{id}/pay")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> pay(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        TradeOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 0) {
            return R.fail("仅待支付订单可以支付");
        }
        String payMethod = body == null ? "" : body.getOrDefault("payMethod", "");
        if (payMethod.isBlank()) {
            payMethod = "微信支付";
        }
        order.setStatus(1);
        order.setPayMethod(payMethod);
        order.setPayTime(LocalDateTime.now());
        orderDao.update(order);

        BigDecimal amount = order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount();
        TradeFlow flow = new TradeFlow();
        flow.setOrderNo(order.getOrderNo());
        flow.setCustomerName(order.getCustomerName());
        flow.setFlowType("支付");
        flow.setAmount(amount);
        flow.setPayMethod(payMethod);
        flow.setOperator(userHelper.currentName());
        flow.setRemark("订单支付");
        flow.setSys001(LocalDateTime.now());
        flow.setSys005(1);
        flowDao.insert(flow);

        TradeCustomer customer = customerDao.selectOneById(order.getCustomerId());
        if (customer != null) {
            customer.setOrderCount((customer.getOrderCount() == null ? 0 : customer.getOrderCount()) + 1);
            BigDecimal spent = customer.getTotalSpent() == null ? BigDecimal.ZERO : customer.getTotalSpent();
            customer.setTotalSpent(spent.add(amount));
            customerDao.update(customer);
        }
        return R.ok();
    }

    @PostMapping("/{id}/ship")
    public R<Void> ship(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        TradeOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 1) {
            return R.fail("仅待发货订单可以发货");
        }
        String expressCompany = body == null ? "" : body.getOrDefault("expressCompany", "");
        String expressNo = body == null ? "" : body.getOrDefault("expressNo", "");
        if (expressNo.isBlank()) {
            return R.fail("请填写物流单号");
        }
        order.setExpressCompany(expressCompany);
        order.setExpressNo(expressNo);
        order.setStatus(2);
        order.setShipTime(LocalDateTime.now());
        return orderDao.update(order) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/{id}/complete")
    public R<Void> complete(@PathVariable Long id) {
        TradeOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 2) {
            return R.fail("仅已发货订单可以完成");
        }
        order.setStatus(3);
        order.setFinishTime(LocalDateTime.now());
        return orderDao.update(order) > 0 ? R.ok() : R.fail();
    }

    /**
     * 取消：仅待支付订单可取消，取消后恢复库存与销量
     */
    @PostMapping("/{id}/cancel")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> cancel(@PathVariable Long id) {
        TradeOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (orderDao.cancelIfPending(id) == 0) {
            return R.fail("仅待支付订单可以取消");
        }
        restoreGoods(order, "取消回补");
        return R.ok();
    }

    /**
     * 退款：已支付订单可退款，退款后恢复库存、回退买家累计消费并记退款流水
     */
    @PostMapping("/{id}/refund")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> refund(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        TradeOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        BigDecimal amount = order.getTotalAmount() == null ? BigDecimal.ZERO : order.getTotalAmount();
        String reason = body == null ? "" : body.getOrDefault("reason", "");
        if (orderDao.refundIfPaid(id) == 0) {
            return R.fail("仅已支付订单可以退款");
        }
        restoreGoods(order, "退款回补");

        String payMethod = order.getPayMethod() == null ? "" : order.getPayMethod();
        TradeFlow flow = new TradeFlow();
        flow.setOrderNo(order.getOrderNo());
        flow.setCustomerName(order.getCustomerName());
        flow.setFlowType("退款");
        flow.setAmount(amount.negate());
        flow.setPayMethod(payMethod);
        flow.setOperator(userHelper.currentName());
        flow.setRemark(reason.isBlank() ? "订单退款" : reason);
        flow.setSys001(LocalDateTime.now());
        flow.setSys005(1);
        flowDao.insert(flow);

        TradeCustomer customer = customerDao.selectOneById(order.getCustomerId());
        if (customer != null) {
            customer.setOrderCount(Math.max(0,
                    (customer.getOrderCount() == null ? 0 : customer.getOrderCount()) - 1));
            BigDecimal spent = customer.getTotalSpent() == null ? BigDecimal.ZERO : customer.getTotalSpent();
            customer.setTotalSpent(spent.subtract(amount).max(BigDecimal.ZERO));
            customerDao.update(customer);
        }
        return R.ok();
    }

    /** 仅已取消订单可删除，已支付流转订单保留交易留痕 */
    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        TradeOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 4) {
            return R.fail("仅已取消订单可以删除，已支付订单需保留交易留痕");
        }
        return orderDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private void restoreGoods(TradeOrder order, String changeType) {
        TradeGoods goods = goodsDao.selectOneById(order.getGoodsId());
        if (goods == null) {
            return;
        }
        int beforeStock = goods.getStock() == null ? 0 : goods.getStock();
        int quantity = order.getQuantity() == null ? 0 : order.getQuantity();
        if (quantity <= 0 || goodsDao.restoreStock(goods.getId(), quantity) == 0) {
            return;
        }
        TradeGoods updated = goodsDao.selectOneById(goods.getId());
        int afterStock = updated == null ? beforeStock + quantity : updated.getStock();
        writeStockLog(goods, beforeStock, afterStock, changeType, order.getOrderNo(),
                changeType.equals("退款回补") ? "订单退款恢复库存" : "订单取消恢复库存");
    }

    private void writeStockLog(TradeGoods goods, int beforeStock, int afterStock,
                               String changeType, String bizNo, String remark) {
        TradeStockLog log = new TradeStockLog();
        log.setGoodsId(goods.getId());
        log.setGoodsName(goods.getName());
        log.setChangeType(changeType);
        log.setChangeQty(afterStock - beforeStock);
        log.setBeforeStock(beforeStock);
        log.setAfterStock(afterStock);
        log.setBizNo(bizNo == null ? "" : bizNo);
        log.setOperator(userHelper.currentName());
        log.setRemark(remark == null ? "" : remark);
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        stockLogDao.insert(log);
    }

    private Long longValue(Object value) {
        return value == null ? null : Long.valueOf(value.toString());
    }

    private String strValue(Object value) {
        return value == null ? "" : value.toString();
    }

    private String genNo() {
        return "DD" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
