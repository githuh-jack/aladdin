package com.aladdin.system.trade.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.trade.dao.TradeCategoryDao;
import com.aladdin.system.trade.dao.TradeGoodsDao;
import com.aladdin.system.trade.entity.TradeCategory;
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

/**
 * 网上交易-商品分类
 *
 * @author cles
 * @date 2026/12/01
 */
@RestController
@RequestMapping("/trade/category")
public class TradeCategoryController {

    private final TradeCategoryDao categoryDao;
    private final TradeGoodsDao goodsDao;

    public TradeCategoryController(TradeCategoryDao categoryDao, TradeGoodsDao goodsDao) {
        this.categoryDao = categoryDao;
        this.goodsDao = goodsDao;
    }

    @GetMapping("/page")
    public R<PageResult<TradeCategory>> page(PageQuery pageQuery,
                                             @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword));
        }
        wrapper.orderBy(new QueryColumn("sort"), true).orderBy(new QueryColumn("id"), false);
        Page<TradeCategory> page = categoryDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 商品维护可选分类：仅启用分类 */
    @GetMapping("/list")
    public R<List<TradeCategory>> list() {
        return R.ok(categoryDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("sort"), true)));
    }

    @PostMapping
    public R<Void> create(@RequestBody TradeCategory item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("分类名称不能为空");
        }
        item.setId(null);
        if (item.getSort() == null) {
            item.setSort(0);
        }
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return categoryDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody TradeCategory item) {
        if (item.getId() == null) {
            return R.fail("分类ID不能为空");
        }
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("分类名称不能为空");
        }
        TradeCategory old = categoryDao.selectOneById(item.getId());
        if (old == null) {
            return R.fail("分类不存在");
        }
        return categoryDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        Long count = goodsDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("category_id").eq(id)));
        if (count != null && count > 0) {
            return R.fail("该分类下存在商品，无法删除");
        }
        return categoryDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
