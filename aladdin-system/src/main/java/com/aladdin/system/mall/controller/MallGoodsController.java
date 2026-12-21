package com.aladdin.system.mall.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.mall.dao.MallCategoryDao;
import com.aladdin.system.mall.dao.MallGoodsDao;
import com.aladdin.system.mall.dao.MallOrderDao;
import com.aladdin.system.mall.entity.MallCategory;
import com.aladdin.system.mall.entity.MallGoods;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 积分兑换商城-商品管理
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/mall/goods")
public class MallGoodsController {

    private final MallGoodsDao goodsDao;
    private final MallCategoryDao categoryDao;
    private final MallOrderDao orderDao;

    public MallGoodsController(MallGoodsDao goodsDao, MallCategoryDao categoryDao, MallOrderDao orderDao) {
        this.goodsDao = goodsDao;
        this.categoryDao = categoryDao;
        this.orderDao = orderDao;
    }

    @GetMapping("/page")
    public R<PageResult<MallGoods>> page(PageQuery pageQuery,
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
        wrapper.orderBy(new QueryColumn("sort"), true).orderBy(new QueryColumn("id"), false);
        Page<MallGoods> page = goodsDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 兑换下单可选商品：仅返回上架商品 */
    @GetMapping("/list")
    public R<List<MallGoods>> list() {
        return R.ok(goodsDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("sort"), true)));
    }

    @GetMapping("/{id}")
    public R<MallGoods> detail(@PathVariable Long id) {
        MallGoods goods = goodsDao.selectOneById(id);
        return goods == null ? R.fail("商品不存在") : R.ok(goods);
    }

    @PostMapping
    public R<Void> create(@RequestBody MallGoods item) {
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        item.setId(null);
        item.setExchanged(0);
        if (item.getStock() == null) {
            item.setStock(0);
        }
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        if (item.getSort() == null) {
            item.setSort(0);
        }
        item.setCategoryName(categoryName(item.getCategoryId()));
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return goodsDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody MallGoods item) {
        if (item.getId() == null) {
            return R.fail("商品ID不能为空");
        }
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        item.setCategoryName(categoryName(item.getCategoryId()));
        return goodsDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/toggle/{id}")
    public R<Void> toggle(@PathVariable Long id) {
        MallGoods goods = goodsDao.selectOneById(id);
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
            return R.fail("该商品存在兑换订单，无法删除，可改为下架");
        }
        return goodsDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private R<Void> validate(MallGoods item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("商品名称不能为空");
        }
        if (item.getCategoryId() == null) {
            return R.fail("请选择商品分类");
        }
        if (item.getPoints() == null || item.getPoints() <= 0) {
            return R.fail("所需积分必须大于0");
        }
        if (item.getStock() != null && item.getStock() < 0) {
            return R.fail("库存数量不能小于0");
        }
        return null;
    }

    private String categoryName(Long categoryId) {
        if (categoryId == null) {
            return "";
        }
        MallCategory category = categoryDao.selectOneById(categoryId);
        return category == null ? "" : category.getName();
    }
}
