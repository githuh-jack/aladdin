package com.aladdin.system.wms.service;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.system.wms.dao.WmsItemDao;
import com.aladdin.system.wms.dao.WmsLocationDao;
import com.aladdin.system.wms.dao.WmsStockDao;
import com.aladdin.system.wms.dao.WmsStockLogDao;
import com.aladdin.system.wms.dao.WmsWarehouseDao;
import com.aladdin.system.wms.entity.WmsItem;
import com.aladdin.system.wms.entity.WmsLocation;
import com.aladdin.system.wms.entity.WmsStock;
import com.aladdin.system.wms.entity.WmsStockLog;
import com.aladdin.system.wms.entity.WmsWarehouse;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 仓储管理系统-库存变动服务
 * 统一处理入库上架、出库拣货、盘点调整的库存与流水
 *
 * @author cles
 * @date 2026/11/27
 */
@Service
public class WmsStockService {

    private final WmsStockDao stockDao;
    private final WmsStockLogDao logDao;
    private final WmsItemDao itemDao;
    private final WmsLocationDao locationDao;
    private final WmsWarehouseDao warehouseDao;

    public WmsStockService(WmsStockDao stockDao, WmsStockLogDao logDao, WmsItemDao itemDao,
                           WmsLocationDao locationDao, WmsWarehouseDao warehouseDao) {
        this.stockDao = stockDao;
        this.logDao = logDao;
        this.itemDao = itemDao;
        this.locationDao = locationDao;
        this.warehouseDao = warehouseDao;
    }

    /**
     * 变更库存并记录流水
     *
     * @param delta 正数增加、负数减少
     */
    public void applyChange(Long warehouseId, Long locationId, Long itemId, String batchNo,
                            LocalDate productionDate, LocalDate expiryDate, BigDecimal delta,
                            String bizType, String bizNo, String operator, String remark) {
        if (delta == null || delta.signum() == 0) {
            return;
        }
        String batch = batchNo == null ? "" : batchNo;
        WmsStock stock = stockDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("location_id").eq(locationId))
                .and(new QueryColumn("item_id").eq(itemId))
                .and(new QueryColumn("batch_no").eq(batch))
                .limit(1));
        boolean isNew = stock == null;
        if (isNew) {
            if (delta.signum() < 0) {
                throw new BusinessException("库存记录不存在，无法扣减");
            }
            stock = new WmsStock();
            stock.setWarehouseId(warehouseId);
            stock.setLocationId(locationId);
            stock.setItemId(itemId);
            stock.setBatchNo(batch);
            stock.setProductionDate(productionDate);
            stock.setExpiryDate(expiryDate);
            stock.setQty(BigDecimal.ZERO);
            stock.setLockedQty(BigDecimal.ZERO);
            stock.setSys001(LocalDateTime.now());
            stock.setSys005(1);
        }
        fillNames(stock);
        BigDecimal before = nvl(stock.getQty());
        BigDecimal locked = nvl(stock.getLockedQty());
        if (delta.signum() < 0 && before.subtract(locked).compareTo(delta.negate()) < 0) {
            throw new BusinessException("可用库存不足，当前可用 "
                    + before.subtract(locked).stripTrailingZeros().toPlainString());
        }
        BigDecimal after = before.add(delta);
        stock.setQty(after);
        if (isNew) {
            stockDao.insert(stock);
        } else {
            stockDao.update(stock);
        }
        writeLog(stock, delta, before, after, bizType, bizNo, operator, remark);
    }

    /**
     * 出库拣货：扣减库存并释放已锁定数量
     */
    public void pickStock(Long stockId, BigDecimal qty, String bizNo, String operator, String remark) {
        WmsStock stock = stockDao.selectOneById(stockId);
        if (stock == null) {
            throw new BusinessException("出库库存记录不存在");
        }
        BigDecimal before = nvl(stock.getQty());
        BigDecimal locked = nvl(stock.getLockedQty());
        if (before.compareTo(qty) < 0) {
            throw new BusinessException("库存不足，无法拣货");
        }
        if (locked.compareTo(qty) < 0) {
            throw new BusinessException("锁定库存不足，无法拣货");
        }
        stock.setQty(before.subtract(qty));
        stock.setLockedQty(locked.subtract(qty));
        stockDao.update(stock);
        writeLog(stock, qty.negate(), before, stock.getQty(), "出库", bizNo, operator, remark);
    }

    /**
     * 取消出库：释放锁定库存
     */
    public void releaseLock(Long stockId, BigDecimal qty) {
        WmsStock stock = stockDao.selectOneById(stockId);
        if (stock == null || qty == null || qty.signum() <= 0) {
            return;
        }
        BigDecimal locked = nvl(stock.getLockedQty());
        stock.setLockedQty(locked.subtract(qty).max(BigDecimal.ZERO));
        stockDao.update(stock);
    }

    /**
     * 库存调拨：从源库位扣减并调入目标库位，同时记录出入两条流水
     */
    @Transactional(rollbackFor = Exception.class)
    public void transfer(Long stockId, Long targetWarehouseId, Long targetLocationId,
                         BigDecimal qty, String operator, String remark) {
        WmsStock source = stockDao.selectOneById(stockId);
        if (source == null) {
            throw new BusinessException("库存记录不存在");
        }
        if (qty == null || qty.signum() <= 0) {
            throw new BusinessException("调拨数量必须大于0");
        }
        BigDecimal available = nvl(source.getQty()).subtract(nvl(source.getLockedQty()));
        if (available.compareTo(qty) < 0) {
            throw new BusinessException("可用库存不足，当前可用 "
                    + available.stripTrailingZeros().toPlainString());
        }
        WmsLocation target = locationDao.selectOneById(targetLocationId);
        if (target == null) {
            throw new BusinessException("目标库位不存在");
        }
        Long targetWarehouse = targetWarehouseId != null ? targetWarehouseId : target.getWarehouseId();
        if (targetWarehouse == null) {
            throw new BusinessException("目标库位未绑定仓库");
        }
        if (source.getLocationId() != null && source.getLocationId().equals(targetLocationId)) {
            throw new BusinessException("目标库位不能与当前库位相同");
        }
        String bizNo = "TF" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
        String memo = remark == null || remark.isBlank() ? "库位调拨" : remark;
        applyChange(source.getWarehouseId(), source.getLocationId(), source.getItemId(), source.getBatchNo(),
                source.getProductionDate(), source.getExpiryDate(), qty.negate(),
                "调拨出", bizNo, operator, memo);
        applyChange(targetWarehouse, targetLocationId, source.getItemId(), source.getBatchNo(),
                source.getProductionDate(), source.getExpiryDate(), qty,
                "调拨入", bizNo, operator, memo);
    }

    /**
     * 库存调整：直接将库存改为目标数量
     */
    public void adjustTo(Long stockId, BigDecimal targetQty, String bizNo, String operator, String remark) {
        WmsStock stock = stockDao.selectOneById(stockId);
        if (stock == null) {
            throw new BusinessException("库存记录不存在");
        }
        if (targetQty == null || targetQty.signum() < 0) {
            throw new BusinessException("调整数量不能小于0");
        }
        BigDecimal locked = nvl(stock.getLockedQty());
        if (targetQty.compareTo(locked) < 0) {
            throw new BusinessException("调整数量不能小于锁定数量 " + locked.stripTrailingZeros().toPlainString());
        }
        BigDecimal before = nvl(stock.getQty());
        BigDecimal delta = targetQty.subtract(before);
        if (delta.signum() == 0) {
            return;
        }
        stock.setQty(targetQty);
        stockDao.update(stock);
        writeLog(stock, delta, before, targetQty, "调整", bizNo, operator, remark);
    }

    private void writeLog(WmsStock stock, BigDecimal changeQty, BigDecimal beforeQty, BigDecimal afterQty,
                          String bizType, String bizNo, String operator, String remark) {
        WmsStockLog log = new WmsStockLog();
        log.setBizType(bizType);
        log.setBizNo(bizNo);
        log.setWarehouseId(stock.getWarehouseId());
        log.setLocationId(stock.getLocationId());
        log.setLocationCode(stock.getLocationCode());
        log.setItemId(stock.getItemId());
        log.setItemName(stock.getItemName());
        log.setSku(stock.getSku());
        log.setBatchNo(stock.getBatchNo());
        log.setChangeQty(changeQty);
        log.setBeforeQty(beforeQty);
        log.setAfterQty(afterQty);
        log.setOperator(operator);
        log.setRemark(remark);
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        logDao.insert(log);
    }

    private void fillNames(WmsStock stock) {
        if (stock.getLocationCode() == null || stock.getLocationCode().isBlank()) {
            WmsLocation location = locationDao.selectOneById(stock.getLocationId());
            stock.setLocationCode(location == null ? "" : location.getCode());
        }
        if (stock.getItemName() == null || stock.getItemName().isBlank()) {
            WmsItem item = itemDao.selectOneById(stock.getItemId());
            if (item != null) {
                stock.setItemName(item.getName());
                stock.setSku(item.getSku());
                stock.setUnit(item.getUnit());
                stock.setCostPrice(item.getCostPrice());
            }
        }
        if (stock.getWarehouseName() == null || stock.getWarehouseName().isBlank()) {
            WmsWarehouse warehouse = warehouseDao.selectOneById(stock.getWarehouseId());
            stock.setWarehouseName(warehouse == null ? "" : warehouse.getName());
        }
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
