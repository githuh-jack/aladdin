package com.aladdin.system.wms.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.system.support.SysUserHelper;
import com.aladdin.system.wms.dao.WmsItemDao;
import com.aladdin.system.wms.dao.WmsOutboundItemDao;
import com.aladdin.system.wms.dao.WmsOutboundOrderDao;
import com.aladdin.system.wms.dao.WmsStockDao;
import com.aladdin.system.wms.dao.WmsWarehouseDao;
import com.aladdin.system.wms.entity.WmsItem;
import com.aladdin.system.wms.entity.WmsOutboundItem;
import com.aladdin.system.wms.entity.WmsOutboundOrder;
import com.aladdin.system.wms.entity.WmsStock;
import com.aladdin.system.wms.entity.WmsWarehouse;
import com.aladdin.system.wms.service.WmsStockService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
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
 * 仓储管理系统-出库管理
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/wms/outbound")
public class WmsOutboundController {

    private final WmsOutboundOrderDao orderDao;
    private final WmsOutboundItemDao outboundItemDao;
    private final WmsItemDao itemDao;
    private final WmsWarehouseDao warehouseDao;
    private final WmsStockDao stockDao;
    private final WmsStockService stockService;
    private final SysUserHelper userHelper;

    public WmsOutboundController(WmsOutboundOrderDao orderDao, WmsOutboundItemDao outboundItemDao,
                                 WmsItemDao itemDao, WmsWarehouseDao warehouseDao, WmsStockDao stockDao,
                                 WmsStockService stockService, SysUserHelper userHelper) {
        this.orderDao = orderDao;
        this.outboundItemDao = outboundItemDao;
        this.itemDao = itemDao;
        this.warehouseDao = warehouseDao;
        this.stockDao = stockDao;
        this.stockService = stockService;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<WmsOutboundOrder>> page(PageQuery pageQuery,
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
            wrapper.and(new QueryColumn("order_no").like(keyword)
                    .or(new QueryColumn("customer").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<WmsOutboundOrder> page = orderDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        WmsOutboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("出库单不存在");
        }
        List<WmsOutboundItem> items = outboundItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id))
                .orderBy(new QueryColumn("id"), true));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", order);
        data.put("items", items);
        return R.ok(data);
    }

    @PostMapping
    @Transactional
    public R<Void> create(@RequestBody WmsOutboundOrder order) {
        String error = prepare(order);
        if (error != null) {
            return R.fail(error);
        }
        order.setOrderNo(genNo("CK"));
        order.setStatus(0);
        order.setCreatorId(userHelper.currentId());
        order.setCreatorName(userHelper.currentName());
        order.setSys001(LocalDateTime.now());
        order.setSys005(1);
        orderDao.insert(order);
        saveItems(order);
        return R.ok();
    }

    @PostMapping("/edit")
    @Transactional
    public R<Void> edit(@RequestBody WmsOutboundOrder order) {
        if (order.getId() == null) {
            return R.fail("缺少出库单ID");
        }
        WmsOutboundOrder db = orderDao.selectOneById(order.getId());
        if (db == null) {
            return R.fail("出库单不存在");
        }
        if (db.getStatus() == null || db.getStatus() != 0) {
            return R.fail("仅待分配的出库单可以编辑");
        }
        String error = prepare(order);
        if (error != null) {
            return R.fail(error);
        }
        order.setOrderNo(db.getOrderNo());
        order.setStatus(0);
        orderDao.update(order);
        outboundItemDao.deleteByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(order.getId())));
        saveItems(order);
        return R.ok();
    }

    /**
     * 库存分配：按效期优先选择可用库存并锁定
     */
    @PostMapping("/allocate/{id}")
    @Transactional
    public R<Void> allocate(@PathVariable Long id) {
        WmsOutboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("出库单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 0) {
            return R.fail("仅待分配的出库单可以分配库存");
        }
        List<WmsOutboundItem> items = outboundItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        if (items.isEmpty()) {
            return R.fail("出库单没有明细");
        }
        for (WmsOutboundItem item : items) {
            WmsStock stock = pickStock(order.getWarehouseId(), item.getItemId(), item.getQty());
            if (stock == null) {
                throw new BusinessException("物料 " + item.getItemName() + " 可用库存不足");
            }
            item.setStockId(stock.getId());
            item.setLocationId(stock.getLocationId());
            item.setLocationCode(stock.getLocationCode());
            item.setBatchNo(stock.getBatchNo());
            item.setAllocatedQty(item.getQty());
            outboundItemDao.update(item);
            stock.setLockedQty(nvl(stock.getLockedQty()).add(item.getQty()));
            stockDao.update(stock);
        }
        order.setStatus(1);
        orderDao.update(order);
        return R.ok();
    }

    /**
     * 拣货：待拣货(1) -> 已拣货(2)，扣减库存并释放锁定数量
     */
    @PostMapping("/pick/{id}")
    @Transactional
    public R<Void> pick(@PathVariable Long id) {
        WmsOutboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("出库单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 1) {
            return R.fail("仅待拣货的出库单可以拣货");
        }
        List<WmsOutboundItem> items = outboundItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        for (WmsOutboundItem item : items) {
            if (item.getStockId() == null) {
                return R.fail("物料 " + item.getItemName() + " 尚未分配库存");
            }
            BigDecimal qty = item.getAllocatedQty() == null ? item.getQty() : item.getAllocatedQty();
            stockService.pickStock(item.getStockId(), qty, order.getOrderNo(),
                    userHelper.currentName(), "出库拣货");
            item.setPickedQty(qty);
            outboundItemDao.update(item);
        }
        order.setStatus(2);
        order.setPicker(userHelper.currentName());
        orderDao.update(order);
        return R.ok();
    }

    /**
     * 发货：已拣货(2) -> 已发货(3)，仅记录发货时间，不再变动库存
     */
    @PostMapping("/ship/{id}")
    public R<Void> ship(@PathVariable Long id) {
        WmsOutboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("出库单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 2) {
            return R.fail("仅已拣货的出库单可以发货");
        }
        order.setStatus(3);
        order.setShipTime(LocalDateTime.now());
        orderDao.update(order);
        return R.ok();
    }

    /**
     * 取消出库：待分配(0)/待拣货(1)可取消；待拣货需先释放已锁定库存
     */
    @PostMapping("/cancel/{id}")
    @Transactional
    public R<Void> cancel(@PathVariable Long id) {
        WmsOutboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("出库单不存在");
        }
        if (order.getStatus() == null || (order.getStatus() != 0 && order.getStatus() != 1)) {
            return R.fail("已拣货的出库单不能取消");
        }
        if (order.getStatus() == 1) {
            List<WmsOutboundItem> items = outboundItemDao.selectListByQuery(QueryWrapper.create()
                    .where(new QueryColumn("order_id").eq(id)));
            for (WmsOutboundItem item : items) {
                if (item.getStockId() != null && item.getAllocatedQty() != null) {
                    stockService.releaseLock(item.getStockId(), item.getAllocatedQty());
                }
            }
        }
        order.setStatus(4);
        orderDao.update(order);
        return R.ok();
    }

    @PostMapping("/remove/{id}")
    @Transactional
    public R<Void> remove(@PathVariable Long id) {
        WmsOutboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("出库单不存在");
        }
        if (order.getStatus() != null && order.getStatus() != 0 && order.getStatus() != 4) {
            return R.fail("仅待分配或已取消的出库单可以删除");
        }
        outboundItemDao.deleteByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        return orderDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private WmsStock pickStock(Long warehouseId, Long itemId, BigDecimal qty) {
        List<WmsStock> stocks = stockDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("warehouse_id").eq(warehouseId))
                .and(new QueryColumn("item_id").eq(itemId))
                .orderBy(new QueryColumn("expiry_date"), true)
                .orderBy(new QueryColumn("id"), true));
        for (WmsStock stock : stocks) {
            BigDecimal available = nvl(stock.getQty()).subtract(nvl(stock.getLockedQty()));
            if (available.compareTo(qty) >= 0) {
                return stock;
            }
        }
        return null;
    }

    private String prepare(WmsOutboundOrder order) {
        if (order.getWarehouseId() == null) {
            return "请选择出库仓库";
        }
        WmsWarehouse warehouse = warehouseDao.selectOneById(order.getWarehouseId());
        if (warehouse == null) {
            return "仓库不存在";
        }
        order.setWarehouseName(warehouse.getName());
        if (warehouse.getStatus() != null && warehouse.getStatus() == 0) {
            return "仓库已停用";
        }
        if (order.getItems() == null || order.getItems().isEmpty()) {
            return "请至少添加一条出库明细";
        }
        BigDecimal total = BigDecimal.ZERO;
        for (WmsOutboundItem item : order.getItems()) {
            if (item.getItemId() == null) {
                return "出库明细未选择物料";
            }
            if (item.getQty() == null || item.getQty().signum() <= 0) {
                return "出库数量必须大于0";
            }
            WmsItem wmsItem = itemDao.selectOneById(item.getItemId());
            if (wmsItem == null) {
                return "物料不存在";
            }
            item.setItemName(wmsItem.getName());
            item.setSku(wmsItem.getSku());
            item.setUnit(wmsItem.getUnit());
            total = total.add(item.getQty());
        }
        order.setItemCount(order.getItems().size());
        order.setTotalQty(total);
        return null;
    }

    private void saveItems(WmsOutboundOrder order) {
        for (WmsOutboundItem item : order.getItems()) {
            item.setId(null);
            item.setOrderId(order.getId());
            item.setAllocatedQty(BigDecimal.ZERO);
            item.setPickedQty(BigDecimal.ZERO);
            item.setStockId(null);
            item.setLocationId(null);
            item.setLocationCode("");
            item.setBatchNo("");
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            outboundItemDao.insert(item);
        }
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String genNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
