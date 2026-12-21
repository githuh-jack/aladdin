package com.aladdin.system.wms.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.wms.dao.WmsItemDao;
import com.aladdin.system.wms.dao.WmsSupplierDao;
import com.aladdin.system.wms.entity.WmsItem;
import com.aladdin.system.wms.entity.WmsSupplier;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 仓储管理系统-物料与供应商
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/wms")
public class WmsItemController {

    private final WmsItemDao itemDao;
    private final WmsSupplierDao supplierDao;

    public WmsItemController(WmsItemDao itemDao, WmsSupplierDao supplierDao) {
        this.itemDao = itemDao;
        this.supplierDao = supplierDao;
    }

    // ==================== 物料 ====================

    @GetMapping("/item/page")
    public R<PageResult<WmsItem>> itemPage(PageQuery pageQuery,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("sku").like(keyword))
                    .or(new QueryColumn("barcode").like(keyword)));
        }
        if (category != null && !category.isBlank()) {
            wrapper.and(new QueryColumn("category").like(category));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<WmsItem> page = itemDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/item/list")
    public R<List<WmsItem>> itemList() {
        return R.ok(itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("sku"), true)));
    }

    @PostMapping("/item")
    public R<Void> createItem(@RequestBody WmsItem item) {
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        if (item.getBatchFlag() == null) {
            item.setBatchFlag(0);
        }
        if (item.getExpiryFlag() == null) {
            item.setExpiryFlag(0);
        }
        if (item.getSafetyStock() == null) {
            item.setSafetyStock(BigDecimal.ZERO);
        }
        if (item.getMaxStock() == null) {
            item.setMaxStock(BigDecimal.ZERO);
        }
        if (item.getCostPrice() == null) {
            item.setCostPrice(BigDecimal.ZERO);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return itemDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/item/edit")
    public R<Void> editItem(@RequestBody WmsItem item) {
        return itemDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/item/remove/{id}")
    public R<Void> removeItem(@PathVariable Long id) {
        return itemDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 供应商 ====================

    @GetMapping("/supplier/page")
    public R<PageResult<WmsSupplier>> supplierPage(PageQuery pageQuery,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("code").like(keyword))
                    .or(new QueryColumn("contact").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<WmsSupplier> page = supplierDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/supplier/list")
    public R<List<WmsSupplier>> supplierList() {
        return R.ok(supplierDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("code"), true)));
    }

    @PostMapping("/supplier")
    public R<Void> createSupplier(@RequestBody WmsSupplier item) {
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return supplierDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/supplier/edit")
    public R<Void> editSupplier(@RequestBody WmsSupplier item) {
        return supplierDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/supplier/remove/{id}")
    public R<Void> removeSupplier(@PathVariable Long id) {
        return supplierDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
