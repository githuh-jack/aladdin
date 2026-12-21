package com.aladdin.system.trade.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.support.SysUserHelper;
import com.aladdin.system.trade.dao.TradeCategoryDao;
import com.aladdin.system.trade.dao.TradeGoodsDao;
import com.aladdin.system.trade.dao.TradeOrderDao;
import com.aladdin.system.trade.dao.TradeStockLogDao;
import com.aladdin.system.trade.entity.TradeCategory;
import com.aladdin.system.trade.entity.TradeGoods;
import com.aladdin.system.trade.entity.TradeStockLog;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 网上交易-商品管理
 *
 * @author cles
 * @date 2026/12/01
 */
@RestController
@RequestMapping("/trade/goods")
public class TradeGoodsController {

    private final TradeGoodsDao goodsDao;
    private final TradeCategoryDao categoryDao;
    private final TradeOrderDao orderDao;
    private final TradeStockLogDao stockLogDao;
    private final SysUserHelper userHelper;

    public TradeGoodsController(TradeGoodsDao goodsDao, TradeCategoryDao categoryDao, TradeOrderDao orderDao,
                                TradeStockLogDao stockLogDao, SysUserHelper userHelper) {
        this.goodsDao = goodsDao;
        this.categoryDao = categoryDao;
        this.orderDao = orderDao;
        this.stockLogDao = stockLogDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<TradeGoods>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Long categoryId,
                                          @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword));
        }
        if (categoryId != null) {
            wrapper.and(new QueryColumn("category_id").eq(categoryId));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<TradeGoods> page = goodsDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 下单可选商品：上架且库存充足 */
    @GetMapping("/list")
    public R<List<TradeGoods>> list() {
        return R.ok(goodsDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .and(new QueryColumn("stock").gt(0))
                .orderBy(new QueryColumn("id"), false)));
    }

    @GetMapping("/{id}")
    public R<TradeGoods> detail(@PathVariable Long id) {
        TradeGoods goods = goodsDao.selectOneById(id);
        return goods == null ? R.fail("商品不存在") : R.ok(goods);
    }

    @PostMapping
    public R<Void> create(@RequestBody TradeGoods item) {
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        item.setId(null);
        if (item.getStock() == null) {
            item.setStock(0);
        }
        item.setSales(0);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setCategoryName(categoryName(item.getCategoryId()));
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        if (goodsDao.insert(item) <= 0) {
            return R.fail();
        }
        if (item.getStock() != null && item.getStock() > 0) {
            writeLog(item, 0, item.getStock(), "补货", null, "新增商品初始库存");
        }
        return R.ok();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody TradeGoods item) {
        if (item.getId() == null) {
            return R.fail("商品ID不能为空");
        }
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        TradeGoods old = goodsDao.selectOneById(item.getId());
        if (old == null) {
            return R.fail("商品不存在");
        }
        item.setCategoryName(categoryName(item.getCategoryId()));
        item.setSales(old.getSales());
        if (goodsDao.update(item) <= 0) {
            return R.fail();
        }
        int beforeStock = old.getStock() == null ? 0 : old.getStock();
        int afterStock = item.getStock() == null ? beforeStock : item.getStock();
        if (beforeStock != afterStock) {
            TradeGoods latest = goodsDao.selectOneById(item.getId());
            writeLog(latest, beforeStock, afterStock, "调整", null, "编辑商品调整库存");
        }
        return R.ok();
    }

    /** 补货：增加商品库存并记录流水 */
    @PostMapping("/{id}/replenish")
    public R<Void> replenish(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        TradeGoods goods = goodsDao.selectOneById(id);
        if (goods == null) {
            return R.fail("商品不存在");
        }
        int quantity;
        try {
            quantity = Integer.parseInt(String.valueOf(body.get("quantity")));
        } catch (Exception e) {
            return R.fail("请填写有效的补货数量");
        }
        if (quantity <= 0) {
            return R.fail("补货数量必须大于0");
        }
        int beforeStock = goods.getStock() == null ? 0 : goods.getStock();
        goods.setStock(beforeStock + quantity);
        if (goodsDao.update(goods) <= 0) {
            return R.fail();
        }
        String remark = body.get("remark") == null ? "商品补货" : String.valueOf(body.get("remark"));
        writeLog(goods, beforeStock, goods.getStock(), "补货", null, remark);
        return R.ok();
    }

    /** 库存流水 */
    @GetMapping("/{id}/logs")
    public R<PageResult<TradeStockLog>> logs(@PathVariable Long id, PageQuery pageQuery) {
        Page<TradeStockLog> page = stockLogDao.paginate(pageQuery.getPage(), pageQuery.getLimit(),
                QueryWrapper.create()
                        .and(new QueryColumn("goods_id").eq(id))
                        .orderBy(new QueryColumn("id"), false));
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(),
                page.getTotalRow(), page.getRecords()));
    }

    @PostMapping("/toggle/{id}")
    public R<Void> toggle(@PathVariable Long id) {
        TradeGoods goods = goodsDao.selectOneById(id);
        if (goods == null) {
            return R.fail("商品不存在");
        }
        goods.setStatus(goods.getStatus() != null && goods.getStatus() == 1 ? 0 : 1);
        return goodsDao.update(goods) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        Long orderCount = orderDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("goods_id").eq(id)));
        if (orderCount != null && orderCount > 0) {
            return R.fail("该商品存在交易订单，无法删除，可改为下架");
        }
        return goodsDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private R<Void> validate(TradeGoods item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("商品名称不能为空");
        }
        if (item.getCategoryId() == null) {
            return R.fail("请选择商品分类");
        }
        if (item.getPrice() == null || item.getPrice().signum() <= 0) {
            return R.fail("商品售价必须大于0");
        }
        if (item.getStock() != null && item.getStock() < 0) {
            return R.fail("库存数量不能小于0");
        }
        return null;
    }

    private void writeLog(TradeGoods goods, int beforeStock, int afterStock,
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

    private String categoryName(Long categoryId) {
        if (categoryId == null) {
            return "";
        }
        TradeCategory category = categoryDao.selectOneById(categoryId);
        return category == null ? "" : category.getName();
    }
}
