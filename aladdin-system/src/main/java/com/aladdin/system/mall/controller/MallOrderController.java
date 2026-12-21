package com.aladdin.system.mall.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.mall.dao.MallGoodsDao;
import com.aladdin.system.mall.dao.MallMemberDao;
import com.aladdin.system.mall.dao.MallOrderDao;
import com.aladdin.system.mall.dao.MallPointsLogDao;
import com.aladdin.system.mall.entity.MallGoods;
import com.aladdin.system.mall.entity.MallMember;
import com.aladdin.system.mall.entity.MallOrder;
import com.aladdin.system.mall.entity.MallPointsLog;
import com.aladdin.system.support.SysUserHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 积分兑换商城-兑换订单
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/mall/order")
public class MallOrderController {

    private final MallOrderDao orderDao;
    private final MallMemberDao memberDao;
    private final MallGoodsDao goodsDao;
    private final MallPointsLogDao pointsLogDao;
    private final SysUserHelper userHelper;

    public MallOrderController(MallOrderDao orderDao, MallMemberDao memberDao, MallGoodsDao goodsDao,
                               MallPointsLogDao pointsLogDao, SysUserHelper userHelper) {
        this.orderDao = orderDao;
        this.memberDao = memberDao;
        this.goodsDao = goodsDao;
        this.pointsLogDao = pointsLogDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<MallOrder>> page(PageQuery pageQuery,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("order_no").like(keyword)
                    .or(new QueryColumn("member_name").like(keyword))
                    .or(new QueryColumn("goods_name").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<MallOrder> page = orderDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<MallOrder> detail(@PathVariable Long id) {
        MallOrder order = orderDao.selectOneById(id);
        return order == null ? R.fail("订单不存在") : R.ok(order);
    }

    /**
     * 新增兑换：校验会员积分与商品库存，扣减积分/库存并生成订单与积分流水
     */
    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    public R<Void> create(@RequestBody Map<String, Object> body) {
        Long memberId = longValue(body.get("memberId"));
        Long goodsId = longValue(body.get("goodsId"));
        int quantity;
        try {
            quantity = body.get("quantity") == null ? 1 : Integer.parseInt(body.get("quantity").toString());
        } catch (NumberFormatException e) {
            return R.fail("兑换数量格式不正确");
        }
        if (memberId == null || goodsId == null) {
            return R.fail("请选择会员和商品");
        }
        if (quantity <= 0 || quantity > 999) {
            return R.fail("兑换数量需在1-999之间");
        }
        MallMember member = memberDao.selectOneById(memberId);
        if (member == null || member.getStatus() == null || member.getStatus() != 1) {
            return R.fail("会员不存在或已停用");
        }
        MallGoods goods = goodsDao.selectOneById(goodsId);
        if (goods == null || goods.getStatus() == null || goods.getStatus() != 1) {
            return R.fail("商品不存在或已下架");
        }
        int stock = goods.getStock() == null ? 0 : goods.getStock();
        if (stock < quantity) {
            return R.fail("商品库存不足");
        }
        int unitPoints = goods.getPoints() == null ? 0 : goods.getPoints();
        int totalPoints;
        try {
            totalPoints = Math.multiplyExact(unitPoints, quantity);
        } catch (ArithmeticException e) {
            return R.fail("兑换积分超出允许范围");
        }
        if (totalPoints <= 0) {
            return R.fail("商品积分配置异常");
        }
        int memberPoints = member.getPoints() == null ? 0 : member.getPoints();
        if (memberPoints < totalPoints) {
            return R.fail("会员积分不足");
        }

        MallOrder order = new MallOrder();
        order.setOrderNo(genNo());
        order.setMemberId(member.getId());
        order.setMemberName(member.getName());
        String phone = strValue(body.get("phone"));
        order.setPhone(phone.isBlank() ? member.getPhone() : phone);
        order.setGoodsId(goods.getId());
        order.setGoodsName(goods.getName());
        order.setCategoryName(goods.getCategoryName());
        order.setPoints(unitPoints);
        order.setQuantity(quantity);
        order.setTotalPoints(totalPoints);
        order.setStatus(0);
        String receiver = strValue(body.get("receiver"));
        order.setReceiver(receiver.isBlank() ? member.getName() : receiver);
        order.setAddress(strValue(body.get("address")));
        order.setRemark(strValue(body.get("remark")));
        order.setSys001(LocalDateTime.now());
        order.setSys005(1);
        if (order.getAddress().isBlank()) {
            return R.fail("请填写收货地址");
        }

        // 先原子扣库存，再原子扣积分；任一步失败抛异常回滚已扣减数据
        if (goodsDao.deductStock(goods.getId(), quantity) == 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "商品库存不足");
        }
        if (memberDao.deductPoints(member.getId(), totalPoints) == 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "会员积分不足");
        }

        orderDao.insert(order);
        MallMember updated = memberDao.selectOneById(memberId);
        addLog(updated == null ? member : updated, -totalPoints, "兑换", order.getOrderNo(),
                "兑换「" + goods.getName() + "」x" + quantity);
        return R.ok();
    }

    @PostMapping("/{id}/ship")
    public R<Void> ship(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        MallOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 0) {
            return R.fail("仅待发货订单可以发货");
        }
        order.setExpressCompany(body == null ? "" : body.getOrDefault("expressCompany", ""));
        order.setExpressNo(body == null ? "" : body.getOrDefault("expressNo", ""));
        if (order.getExpressNo() == null || order.getExpressNo().isBlank()) {
            return R.fail("请填写物流单号");
        }
        order.setStatus(1);
        order.setShipTime(LocalDateTime.now());
        return orderDao.update(order) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/{id}/complete")
    public R<Void> complete(@PathVariable Long id) {
        MallOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 1) {
            return R.fail("仅已发货订单可以完成");
        }
        order.setStatus(2);
        order.setFinishTime(LocalDateTime.now());
        return orderDao.update(order) > 0 ? R.ok() : R.fail();
    }

    /**
     * 取消订单：仅待发货订单可取消，取消后返还积分并恢复商品库存
     */
    @PostMapping("/{id}/cancel")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> cancel(@PathVariable Long id) {
        MallOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        // 原子状态流转，避免并发取消重复返还积分与库存
        if (orderDao.cancelIfPending(id) == 0) {
            return R.fail("仅待发货订单可以取消");
        }

        int totalPoints = order.getTotalPoints() == null ? 0 : order.getTotalPoints();
        if (totalPoints > 0 && memberDao.refundPoints(order.getMemberId(), totalPoints) > 0) {
            MallMember updated = memberDao.selectOneById(order.getMemberId());
            if (updated != null) {
                addLog(updated, totalPoints, "取消返还", order.getOrderNo(), "取消兑换订单返还积分");
            }
        }

        int quantity = order.getQuantity() == null ? 0 : order.getQuantity();
        if (quantity > 0) {
            goodsDao.restoreStock(order.getGoodsId(), quantity);
        }
        return R.ok();
    }

    /**
     * 售后退款：已发货/已完成订单可退款，返还积分并恢复商品库存
     */
    @PostMapping("/{id}/refund")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> refund(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        MallOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        String refundRemark = body == null ? "" : body.getOrDefault("refundRemark", "");
        // 原子状态流转，避免并发退款重复返还积分与库存
        if (orderDao.refundIfShipped(id, refundRemark) == 0) {
            return R.fail("仅已发货/已完成订单可以退款");
        }

        int totalPoints = order.getTotalPoints() == null ? 0 : order.getTotalPoints();
        if (totalPoints > 0 && memberDao.refundPoints(order.getMemberId(), totalPoints) > 0) {
            MallMember updated = memberDao.selectOneById(order.getMemberId());
            if (updated != null) {
                addLog(updated, totalPoints, "售后退款", order.getOrderNo(),
                        "订单退款返还积分：" + refundRemark);
            }
        }

        int quantity = order.getQuantity() == null ? 0 : order.getQuantity();
        if (quantity > 0) {
            goodsDao.restoreStock(order.getGoodsId(), quantity);
        }
        return R.ok();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        MallOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("订单不存在");
        }
        if (order.getStatus() != null && (order.getStatus() == 0 || order.getStatus() == 1)) {
            return R.fail("进行中的订单不能删除");
        }
        if (order.getStatus() != null && order.getStatus() == 4) {
            return R.fail("已退款订单不允许删除");
        }
        return orderDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private void addLog(MallMember member, int changePoints, String bizType, String bizNo, String remark) {
        MallPointsLog log = new MallPointsLog();
        log.setMemberId(member.getId());
        log.setMemberName(member.getName());
        log.setChangePoints(changePoints);
        log.setBeforePoints((member.getPoints() == null ? 0 : member.getPoints()) - changePoints);
        log.setAfterPoints(member.getPoints());
        log.setBizType(bizType);
        log.setBizNo(bizNo);
        log.setRemark(remark);
        log.setOperator(userHelper.currentName());
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        pointsLogDao.insert(log);
    }

    private Long longValue(Object value) {
        return value == null ? null : Long.valueOf(value.toString());
    }

    private String strValue(Object value) {
        return value == null ? "" : value.toString();
    }

    private String genNo() {
        return "DH" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
