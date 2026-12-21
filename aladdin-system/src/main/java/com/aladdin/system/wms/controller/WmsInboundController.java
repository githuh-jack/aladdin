package com.aladdin.system.wms.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.support.SysUserHelper;
import com.aladdin.system.wms.dao.WmsInboundItemDao;
import com.aladdin.system.wms.dao.WmsInboundOrderDao;
import com.aladdin.system.wms.dao.WmsItemDao;
import com.aladdin.system.wms.dao.WmsLocationDao;
import com.aladdin.system.wms.dao.WmsSupplierDao;
import com.aladdin.system.wms.dao.WmsWarehouseDao;
import com.aladdin.system.wms.entity.WmsInboundItem;
import com.aladdin.system.wms.entity.WmsInboundOrder;
import com.aladdin.system.wms.entity.WmsItem;
import com.aladdin.system.wms.entity.WmsLocation;
import com.aladdin.system.wms.entity.WmsSupplier;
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
 * 仓储管理系统-入库管理
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/wms/inbound")
public class WmsInboundController {

    private final WmsInboundOrderDao orderDao;
    private final WmsInboundItemDao inboundItemDao;
    private final WmsWarehouseDao warehouseDao;
    private final WmsSupplierDao supplierDao;
    private final WmsItemDao itemDao;
    private final WmsLocationDao locationDao;
    private final WmsStockService stockService;
    private final SysUserHelper userHelper;

    public WmsInboundController(WmsInboundOrderDao orderDao, WmsInboundItemDao inboundItemDao,
                                WmsWarehouseDao warehouseDao, WmsSupplierDao supplierDao,
                                WmsItemDao itemDao, WmsLocationDao locationDao,
                                WmsStockService stockService, SysUserHelper userHelper) {
        this.orderDao = orderDao;
        this.inboundItemDao = inboundItemDao;
        this.warehouseDao = warehouseDao;
        this.supplierDao = supplierDao;
        this.itemDao = itemDao;
        this.locationDao = locationDao;
        this.stockService = stockService;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<WmsInboundOrder>> page(PageQuery pageQuery,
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
                    .or(new QueryColumn("supplier_name").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<WmsInboundOrder> page = orderDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        WmsInboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("入库单不存在");
        }
        List<WmsInboundItem> items = inboundItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id))
                .orderBy(new QueryColumn("id"), true));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", order);
        data.put("items", items);
        return R.ok(data);
    }

    @PostMapping
    @Transactional
    public R<Void> create(@RequestBody WmsInboundOrder order) {
        String error = prepare(order);
        if (error != null) {
            return R.fail(error);
        }
        order.setOrderNo(genNo("RK"));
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
    public R<Void> edit(@RequestBody WmsInboundOrder order) {
        if (order.getId() == null) {
            return R.fail("缺少入库单ID");
        }
        WmsInboundOrder db = orderDao.selectOneById(order.getId());
        if (db == null) {
            return R.fail("入库单不存在");
        }
        if (db.getStatus() == null || db.getStatus() != 0) {
            return R.fail("仅待收货的入库单可以编辑");
        }
        String error = prepare(order);
        if (error != null) {
            return R.fail(error);
        }
        order.setOrderNo(db.getOrderNo());
        order.setStatus(0);
        orderDao.update(order);
        inboundItemDao.deleteByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(order.getId())));
        saveItems(order);
        return R.ok();
    }

    /**
     * 收货：待收货(0) -> 已收货(1)，按应收入库数量写入实收数量
     */
    @PostMapping("/receive/{id}")
    @Transactional
    public R<Void> receive(@PathVariable Long id) {
        WmsInboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("入库单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 0) {
            return R.fail("仅待收货的入库单可以收货");
        }
        List<WmsInboundItem> items = inboundItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        for (WmsInboundItem item : items) {
            item.setReceivedQty(item.getQty());
            inboundItemDao.update(item);
        }
        order.setStatus(1);
        order.setReceiveTime(LocalDateTime.now());
        orderDao.update(order);
        return R.ok();
    }

    /**
     * 上架：已收货(1) -> 已上架(2)，按明细库位写入库存并记录库存流水
     */
    @PostMapping("/putaway/{id}")
    @Transactional
    public R<Void> putaway(@PathVariable Long id) {
        WmsInboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("入库单不存在");
        }
        if (order.getStatus() == null || order.getStatus() != 1) {
            return R.fail("仅已收货的入库单可以上架");
        }
        List<WmsInboundItem> items = inboundItemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        if (items.isEmpty()) {
            return R.fail("入库单没有明细");
        }
        for (WmsInboundItem item : items) {
            if (item.getLocationId() == null) {
                return R.fail("物料 " + item.getItemName() + " 未指定上架库位");
            }
            BigDecimal qty = item.getReceivedQty() == null || item.getReceivedQty().signum() <= 0
                    ? item.getQty() : item.getReceivedQty();
            stockService.applyChange(order.getWarehouseId(), item.getLocationId(), item.getItemId(),
                    item.getBatchNo(), item.getProductionDate(), item.getExpiryDate(), qty,
                    "入库", order.getOrderNo(), userHelper.currentName(), "入库上架");
            item.setReceivedQty(qty);
            inboundItemDao.update(item);
        }
        order.setStatus(2);
        order.setPutawayTime(LocalDateTime.now());
        orderDao.update(order);
        return R.ok();
    }

    /**
     * 取消入库：仅待收货/已收货状态可取消，已上架不允许取消
     */
    @PostMapping("/cancel/{id}")
    public R<Void> cancel(@PathVariable Long id) {
        WmsInboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("入库单不存在");
        }
        if (order.getStatus() == null || (order.getStatus() != 0 && order.getStatus() != 1)) {
            return R.fail("已上架的入库单不能取消");
        }
        order.setStatus(3);
        orderDao.update(order);
        return R.ok();
    }

    @PostMapping("/remove/{id}")
    @Transactional
    public R<Void> remove(@PathVariable Long id) {
        WmsInboundOrder order = orderDao.selectOneById(id);
        if (order == null) {
            return R.fail("入库单不存在");
        }
        if (order.getStatus() != null && order.getStatus() != 0 && order.getStatus() != 3) {
            return R.fail("仅待收货或已取消的入库单可以删除");
        }
        inboundItemDao.deleteByQuery(QueryWrapper.create()
                .where(new QueryColumn("order_id").eq(id)));
        return orderDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private String prepare(WmsInboundOrder order) {
        if (order.getWarehouseId() == null) {
            return "请选择入库仓库";
        }
        WmsWarehouse warehouse = warehouseDao.selectOneById(order.getWarehouseId());
        if (warehouse == null) {
            return "仓库不存在";
        }
        order.setWarehouseName(warehouse.getName());
        if (warehouse.getStatus() != null && warehouse.getStatus() == 0) {
            return "仓库已停用";
        }
        if (order.getSupplierId() != null) {
            WmsSupplier supplier = supplierDao.selectOneById(order.getSupplierId());
            order.setSupplierName(supplier == null ? "" : supplier.getName());
        } else {
            order.setSupplierName("");
        }
        if (order.getItems() == null || order.getItems().isEmpty()) {
            return "请至少添加一条入库明细";
        }
        BigDecimal total = BigDecimal.ZERO;
        for (WmsInboundItem item : order.getItems()) {
            if (item.getItemId() == null) {
                return "入库明细未选择物料";
            }
            if (item.getQty() == null || item.getQty().signum() <= 0) {
                return "入库数量必须大于0";
            }
            WmsItem wmsItem = itemDao.selectOneById(item.getItemId());
            if (wmsItem == null) {
                return "物料不存在";
            }
            item.setItemName(wmsItem.getName());
            item.setSku(wmsItem.getSku());
            item.setUnit(wmsItem.getUnit());
            if (item.getLocationId() != null) {
                WmsLocation location = locationDao.selectOneById(item.getLocationId());
                if (location == null) {
                    return "库位不存在";
                }
                item.setLocationCode(location.getCode());
            } else {
                return "请为物料 " + wmsItem.getName() + " 指定上架库位";
            }
            total = total.add(item.getQty());
        }
        order.setItemCount(order.getItems().size());
        order.setTotalQty(total);
        return null;
    }

    private void saveItems(WmsInboundOrder order) {
        for (WmsInboundItem item : order.getItems()) {
            item.setId(null);
            item.setOrderId(order.getId());
            if (item.getReceivedQty() == null) {
                item.setReceivedQty(BigDecimal.ZERO);
            }
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            inboundItemDao.insert(item);
        }
    }

    private String genNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
