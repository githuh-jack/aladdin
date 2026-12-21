package com.aladdin.system.wms.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.support.SysUserHelper;
import com.aladdin.system.wms.dao.WmsStockDao;
import com.aladdin.system.wms.dao.WmsStockLogDao;
import com.aladdin.system.wms.entity.WmsStock;
import com.aladdin.system.wms.entity.WmsStockLog;
import com.aladdin.system.wms.service.WmsStockService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 仓储管理系统-库存查询与流水
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/wms/stock")
public class WmsStockController {

    private final WmsStockDao stockDao;
    private final WmsStockLogDao stockLogDao;
    private final WmsStockService stockService;
    private final SysUserHelper userHelper;

    public WmsStockController(WmsStockDao stockDao, WmsStockLogDao stockLogDao,
                              WmsStockService stockService, SysUserHelper userHelper) {
        this.stockDao = stockDao;
        this.stockLogDao = stockLogDao;
        this.stockService = stockService;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<WmsStock>> page(PageQuery pageQuery,
                                        @RequestParam(required = false) Long warehouseId,
                                        @RequestParam(required = false) Long itemId,
                                        @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (warehouseId != null) {
            wrapper.and(new QueryColumn("warehouse_id").eq(warehouseId));
        }
        if (itemId != null) {
            wrapper.and(new QueryColumn("item_id").eq(itemId));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("item_name").like(keyword)
                    .or(new QueryColumn("sku").like(keyword))
                    .or(new QueryColumn("location_code").like(keyword))
                    .or(new QueryColumn("batch_no").like(keyword)));
        }
        wrapper.and(new QueryColumn("qty").gt(0));
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<WmsStock> page = stockDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/log/page")
    public R<PageResult<WmsStockLog>> logPage(PageQuery pageQuery,
                                              @RequestParam(required = false) Long warehouseId,
                                              @RequestParam(required = false) Long itemId,
                                              @RequestParam(required = false) String bizType,
                                              @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (warehouseId != null) {
            wrapper.and(new QueryColumn("warehouse_id").eq(warehouseId));
        }
        if (itemId != null) {
            wrapper.and(new QueryColumn("item_id").eq(itemId));
        }
        if (bizType != null && !bizType.isBlank()) {
            wrapper.and(new QueryColumn("biz_type").eq(bizType));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("item_name").like(keyword)
                    .or(new QueryColumn("biz_no").like(keyword))
                    .or(new QueryColumn("operator").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<WmsStockLog> page = stockLogDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /**
     * 库存调整：直接将库存改为目标数量
     */
    @PostMapping("/adjust")
    public R<Void> adjust(@RequestBody Map<String, Object> body) {
        Long stockId = toLong(body.get("stockId"));
        BigDecimal targetQty = toDecimal(body.get("qty"));
        if (stockId == null || targetQty == null) {
            return R.fail("缺少库存或调整数量");
        }
        String remark = body.get("remark") == null ? "" : String.valueOf(body.get("remark"));
        String bizNo = "ADJ" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        stockService.adjustTo(stockId, targetQty, bizNo, userHelper.currentName(),
                remark.isBlank() ? "手动调整库存" : remark);
        return R.ok();
    }

    /**
     * 库存调拨：源库位扣减，目标库位增加
     */
    @PostMapping("/transfer")
    public R<Void> transfer(@RequestBody Map<String, Object> body) {
        Long stockId = toLong(body.get("stockId"));
        Long targetWarehouseId = toLong(body.get("targetWarehouseId"));
        Long targetLocationId = toLong(body.get("targetLocationId"));
        BigDecimal qty = toDecimal(body.get("qty"));
        if (stockId == null || targetLocationId == null || qty == null) {
            return R.fail("请选择目标库位并填写调拨数量");
        }
        String remark = body.get("remark") == null ? "" : String.valueOf(body.get("remark"));
        stockService.transfer(stockId, targetWarehouseId, targetLocationId, qty,
                userHelper.currentName(), remark);
        return R.ok();
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private BigDecimal toDecimal(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
