package com.aladdin.system.mall.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.mall.dao.MallCategoryDao;
import com.aladdin.system.mall.dao.MallGoodsDao;
import com.aladdin.system.mall.entity.MallCategory;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 积分兑换商城-商品分类
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/mall/category")
public class MallCategoryController {

    private final MallCategoryDao categoryDao;
    private final MallGoodsDao goodsDao;

    public MallCategoryController(MallCategoryDao categoryDao, MallGoodsDao goodsDao) {
        this.categoryDao = categoryDao;
        this.goodsDao = goodsDao;
    }

    @GetMapping("/page")
    public R<PageResult<MallCategory>> page(PageQuery pageQuery,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("sort"), true).orderBy(new QueryColumn("id"), false);
        Page<MallCategory> page = categoryDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/list")
    public R<List<MallCategory>> list() {
        return R.ok(categoryDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("sort"), true)));
    }

    @PostMapping
    public R<Void> create(@RequestBody MallCategory item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("分类名称不能为空");
        }
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        if (item.getSort() == null) {
            item.setSort(0);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return categoryDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody MallCategory item) {
        if (item.getId() == null) {
            return R.fail("分类ID不能为空");
        }
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("分类名称不能为空");
        }
        return categoryDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        Long goodsCount = goodsDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("category_id").eq(id)));
        if (goodsCount != null && goodsCount > 0) {
            return R.fail("该分类下存在商品，无法删除");
        }
        return categoryDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
