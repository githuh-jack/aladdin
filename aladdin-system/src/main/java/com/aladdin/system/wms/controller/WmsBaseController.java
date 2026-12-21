package com.aladdin.system.wms.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.system.wms.dao.WmsItemDao;
import com.aladdin.system.wms.dao.WmsLocationDao;
import com.aladdin.system.wms.dao.WmsSupplierDao;
import com.aladdin.system.wms.dao.WmsWarehouseDao;
import com.aladdin.system.wms.dao.WmsZoneDao;
import com.aladdin.system.wms.entity.WmsItem;
import com.aladdin.system.wms.entity.WmsLocation;
import com.aladdin.system.wms.entity.WmsSupplier;
import com.aladdin.system.wms.entity.WmsWarehouse;
import com.aladdin.system.wms.entity.WmsZone;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 仓储管理系统-基础资料(仓库/库区/库位)
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/wms")
public class WmsBaseController {

    private final WmsWarehouseDao warehouseDao;
    private final WmsZoneDao zoneDao;
    private final WmsLocationDao locationDao;
    private final WmsItemDao itemDao;
    private final WmsSupplierDao supplierDao;

    public WmsBaseController(WmsWarehouseDao warehouseDao, WmsZoneDao zoneDao, WmsLocationDao locationDao,
                             WmsItemDao itemDao, WmsSupplierDao supplierDao) {
        this.warehouseDao = warehouseDao;
        this.zoneDao = zoneDao;
        this.locationDao = locationDao;
        this.itemDao = itemDao;
        this.supplierDao = supplierDao;
    }

    // ==================== 仓库 ====================

    @GetMapping("/warehouse/list")
    public R<List<WmsWarehouse>> warehouseList(@RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("code").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("code"), true);
        return R.ok(warehouseDao.selectListByQuery(wrapper));
    }

    @PostMapping("/warehouse")
    public R<Void> createWarehouse(@RequestBody WmsWarehouse item) {
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return warehouseDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/warehouse/edit")
    public R<Void> editWarehouse(@RequestBody WmsWarehouse item) {
        return warehouseDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/warehouse/remove/{id}")
    public R<Void> removeWarehouse(@PathVariable Long id) {
        Long zoneCount = zoneDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("warehouse_id").eq(id)));
        if (zoneCount != null && zoneCount > 0) {
            return R.fail("该仓库下存在库区，无法删除");
        }
        return warehouseDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 库区 ====================

    @GetMapping("/zone/list")
    public R<List<WmsZone>> zoneList(@RequestParam(required = false) Long warehouseId) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (warehouseId != null) {
            wrapper.and(new QueryColumn("warehouse_id").eq(warehouseId));
        }
        wrapper.orderBy(new QueryColumn("code"), true);
        return R.ok(zoneDao.selectListByQuery(wrapper));
    }

    @PostMapping("/zone")
    public R<Void> createZone(@RequestBody WmsZone item) {
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return zoneDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/zone/edit")
    public R<Void> editZone(@RequestBody WmsZone item) {
        return zoneDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/zone/remove/{id}")
    public R<Void> removeZone(@PathVariable Long id) {
        Long locationCount = locationDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("zone_id").eq(id)));
        if (locationCount != null && locationCount > 0) {
            return R.fail("该库区下存在库位，无法删除");
        }
        return zoneDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 库位 ====================

    @GetMapping("/location/list")
    public R<List<WmsLocation>> locationList(@RequestParam(required = false) Long warehouseId,
                                             @RequestParam(required = false) Long zoneId) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (warehouseId != null) {
            wrapper.and(new QueryColumn("warehouse_id").eq(warehouseId));
        }
        if (zoneId != null) {
            wrapper.and(new QueryColumn("zone_id").eq(zoneId));
        }
        wrapper.orderBy(new QueryColumn("code"), true);
        return R.ok(locationDao.selectListByQuery(wrapper));
    }

    @PostMapping("/location")
    public R<Void> createLocation(@RequestBody WmsLocation item) {
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        if (item.getCapacity() == null) {
            item.setCapacity(0);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return locationDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/location/edit")
    public R<Void> editLocation(@RequestBody WmsLocation item) {
        return locationDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/location/remove/{id}")
    public R<Void> removeLocation(@PathVariable Long id) {
        return locationDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 下拉选项 ====================

    @GetMapping("/options")
    public R<Map<String, Object>> options() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("warehouses", warehouseDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1)).orderBy(new QueryColumn("code"), true)));
        data.put("zones", zoneDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1)).orderBy(new QueryColumn("code"), true)));
        data.put("locations", locationDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1)).orderBy(new QueryColumn("code"), true)));
        List<WmsItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1)).orderBy(new QueryColumn("sku"), true));
        data.put("items", items);
        List<WmsSupplier> suppliers = supplierDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1)).orderBy(new QueryColumn("code"), true));
        data.put("suppliers", suppliers);
        return R.ok(data);
    }
}
