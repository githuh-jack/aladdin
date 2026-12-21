package com.aladdin.system.wms.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.support.SysUserHelper;
import com.aladdin.system.wms.dao.WmsStockDao;
import com.aladdin.system.wms.dao.WmsStocktakeDao;
import com.aladdin.system.wms.dao.WmsStocktakeItemDao;
import com.aladdin.system.wms.dao.WmsWarehouseDao;
import com.aladdin.system.wms.entity.WmsStock;
import com.aladdin.system.wms.entity.WmsStocktake;
import com.aladdin.system.wms.entity.WmsStocktakeItem;
import com.aladdin.system.wms.entity.WmsWarehouse;
import com.aladdin.system.wms.service.WmsStockService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.Data;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 仓储管理系统-库存盘点
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/wms/stocktake")
public class WmsStocktakeController {

    private final WmsStocktakeDao stocktakeDao;
    private final WmsStocktakeItemDao stocktakeItemDao;
    private final WmsStockDao stockDao;
    private final WmsWarehouseDao warehouseDao;
    private final WmsStockService stockService;
    private final SysUserHelper userHelper;

    public WmsStocktakeController(WmsStocktakeDao stocktakeDao, WmsStocktakeItemDao stocktakeItemDao,
                                  WmsStockDao stockDao, WmsWarehouseDao warehouseDao,
                                  WmsStockService stockService, SysUserHelper userHelper) {
        this.stocktakeDao = stocktakeDao;
        this.stocktakeItemDao = stocktakeItemDao;
        this.stockDao = stockDao;
        this.warehouseDao = warehouseDao;
        this.stockService = stockService;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<WmsStocktake>> page(PageQuery pageQuery,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) Long warehouseId,
                                            @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (warehouseId != null) {
            wrapper.and(new QueryColumn("warehouse_id").eq(warehouseId));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("order_no").like(keyword));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<WmsStocktake> page = stocktakeDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        WmsStocktake order = stocktakeDao.selectOneById(id);
        if (order == null) {
            return R.fail("盘点单不存在");
        }
        List<WmsStocktakeItem> items = stocktakeItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id))
                .orderBy(new QueryColumn("id"), true));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", order);
        data.put("items", items);
        return R.ok(data);
    }

    @PostMapping
    @Transactional
    public R<Void> create(@RequestBody WmsStocktake request) {
        if (request.getWarehouseId() == null) {
            return R.fail("请选择盘点仓库");
        }
        WmsWarehouse warehouse = warehouseDao.selectOneById(request.getWarehouseId());
        if (warehouse == null) {
            return R.fail("仓库不存在");
        }
        List<WmsStock> stocks = stockDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("warehouse_id").eq(request.getWarehouseId()))
                .and(new QueryColumn("qty").gt(0))
                .orderBy(new QueryColumn("id"), true));
        if (stocks.isEmpty()) {
            return R.fail("该仓库暂无库存，无需盘点");
        }
        WmsStocktake order = new WmsStocktake();
        order.setOrderNo(genNo("PD"));
        order.setWarehouseId(warehouse.getId());
        order.setWarehouseName(warehouse.getName());
        order.setStatus(0);
        order.setCreatorId(userHelper.currentId());
        order.setCreatorName(userHelper.currentName());
        order.setRemark(request.getRemark());
        order.setItemCount(stocks.size());
        order.setDiffCount(0);
        order.setSys001(LocalDateTime.now());
        order.setSys005(1);
        stocktakeDao.insert(order);
        for (WmsStock stock : stocks) {
            WmsStocktakeItem item = new WmsStocktakeItem();
            item.setOrderId(order.getId());
            item.setStockId(stock.getId());
            item.setLocationId(stock.getLocationId());
            item.setLocationCode(stock.getLocationCode());
            item.setItemId(stock.getItemId());
            item.setItemName(stock.getItemName());
            item.setSku(stock.getSku());
            item.setBatchNo(stock.getBatchNo());
            item.setBookQty(stock.getQty());
            item.setActualQty(null);
            item.setDiffQty(BigDecimal.ZERO);
            item.setStatus(0);
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            stocktakeItemDao.insert(item);
        }
        return R.ok();
    }

    /**
     * 开始盘点：待盘点(0) -> 盘点中(1)
     */
    @PostMapping("/start/{id}")
    public R<Void> start(@PathVariable Long id) {
        WmsStocktake order = stocktakeDao.selectOneById(id);
        if (order == null) {
            return R.fail("盘点单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 0) {
            return R.fail("仅待盘点的盘点单可以开始");
        }
        order.setStatus(1);
        order.setStartTime(LocalDateTime.now());
        stocktakeDao.update(order);
        return R.ok();
    }

    /**
     * 录入实盘数量：自动计算差异数量，仅盘点中状态可录入
     */
    @PostMapping("/record")
    @Transactional
    public R<Void> record(@RequestBody RecordRequest request) {
        if (request.getOrderId() == null || request.getItems() == null) {
            return R.fail("缺少盘点数据");
        }
        WmsStocktake order = stocktakeDao.selectOneById(request.getOrderId());
        if (order == null) {
            return R.fail("盘点单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 1) {
            return R.fail("仅盘点中的盘点单可以录入实盘数量");
        }
        for (RecordItem input : request.getItems()) {
            if (input.getId() == null) {
                continue;
            }
            WmsStocktakeItem item = stocktakeItemDao.selectOneById(input.getId());
            if (item == null) {
                continue;
            }
            BigDecimal actual = input.getActualQty() == null ? BigDecimal.ZERO : input.getActualQty();
            if (actual.signum() < 0) {
                return R.fail("实盘数量不能小于0");
            }
            item.setActualQty(actual);
            item.setDiffQty(actual.subtract(item.getBookQty() == null ? BigDecimal.ZERO : item.getBookQty()));
            item.setStatus(1);
            stocktakeItemDao.update(item);
        }
        return R.ok();
    }

    /**
     * 完成盘点：盘点中(1) -> 已完成(2)，按差异数量调整库存并记录流水
     */
    @PostMapping("/finish/{id}")
    @Transactional
    public R<Void> finish(@PathVariable Long id) {
        WmsStocktake order = stocktakeDao.selectOneById(id);
        if (order == null) {
            return R.fail("盘点单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 1) {
            return R.fail("仅盘点中的盘点单可以完成");
        }
        List<WmsStocktakeItem> items = stocktakeItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        int diffCount = 0;
        for (WmsStocktakeItem item : items) {
            if (item.getActualQty() == null || item.getStockId() == null) {
                continue;
            }
            BigDecimal diff = item.getActualQty().subtract(
                    item.getBookQty() == null ? BigDecimal.ZERO : item.getBookQty());
            if (diff.signum() != 0) {
                stockService.adjustTo(item.getStockId(), item.getActualQty(), order.getOrderNo(),
                        userHelper.currentName(), "盘点差异调整");
                item.setDiffQty(diff);
                stocktakeItemDao.update(item);
                diffCount++;
            }
        }
        order.setStatus(2);
        order.setFinishTime(LocalDateTime.now());
        order.setDiffCount(diffCount);
        stocktakeDao.update(order);
        return R.ok();
    }

    @PostMapping("/cancel/{id}")
    public R<Void> cancel(@PathVariable Long id) {
        WmsStocktake order = stocktakeDao.selectOneById(id);
        if (order == null) {
            return R.fail("盘点单不存在");
        }
        if (order.getStatus() == null || (order.getStatus() != 0 && order.getStatus() != 1)) {
            return R.fail("已完成或已取消的盘点单不能取消");
        }
        order.setStatus(3);
        stocktakeDao.update(order);
        return R.ok();
    }

    @PostMapping("/remove/{id}")
    @Transactional
    public R<Void> remove(@PathVariable Long id) {
        WmsStocktake order = stocktakeDao.selectOneById(id);
        if (order == null) {
            return R.fail("盘点单不存在");
        }
        if (order.getStatus() != null && order.getStatus() != 0 && order.getStatus() != 3) {
            return R.fail("仅待盘点或已取消的盘点单可以删除");
        }
        stocktakeItemDao.deleteByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        return stocktakeDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private String genNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }

    @Data
    public static class RecordRequest {
        private Long orderId;
        private List<RecordItem> items;
    }

    @Data
    public static class RecordItem {
        private Long id;
        private BigDecimal actualQty;
    }
}
