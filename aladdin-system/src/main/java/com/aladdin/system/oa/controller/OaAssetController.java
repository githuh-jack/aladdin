package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaAssetDao;
import com.aladdin.system.oa.dao.OaAssetRecordDao;
import com.aladdin.system.oa.entity.OaAsset;
import com.aladdin.system.oa.entity.OaAssetRecord;
import com.aladdin.system.support.SysUserHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 企业管理系统-固定资产
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/oa/asset")
public class OaAssetController {

    private final OaAssetDao assetDao;
    private final OaAssetRecordDao recordDao;
    private final SysUserHelper userHelper;

    public OaAssetController(OaAssetDao assetDao, OaAssetRecordDao recordDao, SysUserHelper userHelper) {
        this.assetDao = assetDao;
        this.recordDao = recordDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<OaAsset>> page(PageQuery pageQuery,
                                       @RequestParam(required = false) Integer status,
                                       @RequestParam(required = false) String category,
                                       @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (category != null && !category.isBlank()) {
            wrapper.and(new QueryColumn("category").like(category));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("asset_no").like(keyword))
                    .or(new QueryColumn("keeper_name").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<OaAsset> page = assetDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        page.getRecords().forEach(this::fillDepreciation);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 资产统计：数量、原值、净值、月折旧 */
    @GetMapping("/stat")
    public R<Map<String, Object>> stat() {
        List<OaAsset> all = assetDao.selectListByQuery(QueryWrapper.create());
        BigDecimal originalValue = BigDecimal.ZERO;
        BigDecimal netValue = BigDecimal.ZERO;
        BigDecimal monthly = BigDecimal.ZERO;
        int inStock = 0;
        int inUse = 0;
        int repairing = 0;
        int scrapped = 0;
        for (OaAsset asset : all) {
            fillDepreciation(asset);
            originalValue = originalValue.add(asset.getPrice() == null ? BigDecimal.ZERO : asset.getPrice());
            netValue = netValue.add(asset.getNetValue() == null ? BigDecimal.ZERO : asset.getNetValue());
            monthly = monthly.add(asset.getMonthlyDepreciation() == null
                    ? BigDecimal.ZERO : asset.getMonthlyDepreciation());
            int status = asset.getStatus() == null ? 1 : asset.getStatus();
            switch (status) {
                case 2 -> inUse++;
                case 3 -> repairing++;
                case 4 -> scrapped++;
                default -> inStock++;
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", all.size());
        data.put("inStock", inStock);
        data.put("inUse", inUse);
        data.put("repairing", repairing);
        data.put("scrapped", scrapped);
        data.put("originalValue", originalValue.setScale(2, RoundingMode.HALF_UP));
        data.put("netValue", netValue.setScale(2, RoundingMode.HALF_UP));
        data.put("monthlyDepreciation", monthly.setScale(2, RoundingMode.HALF_UP));
        return R.ok(data);
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        OaAsset asset = assetDao.selectOneById(id);
        if (asset == null) {
            return R.fail("资产不存在");
        }
        fillDepreciation(asset);
        List<OaAssetRecord> records = recordDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("asset_id").eq(id))
                .orderBy(new QueryColumn("id"), false));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", asset);
        data.put("records", records);
        return R.ok(data);
    }

    @PostMapping
    public R<Void> create(@RequestBody OaAsset item) {
        item.setId(null);
        if (item.getAssetNo() == null || item.getAssetNo().isBlank()) {
            item.setAssetNo(genNo("ZC"));
        }
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return assetDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody OaAsset item) {
        if (item.getId() == null) {
            return R.fail("缺少资产ID");
        }
        return assetDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @GetMapping("/records/{assetId}")
    public R<List<OaAssetRecord>> records(@PathVariable Long assetId) {
        return R.ok(recordDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("asset_id").eq(assetId))
                .orderBy(new QueryColumn("id"), false)));
    }

    /**
     * 资产操作：领用/借用/归还/维修/报废
     */
    @PostMapping("/action")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> action(@RequestBody Map<String, Object> body) {
        Long assetId = toLong(body.get("assetId"));
        String action = String.valueOf(body.getOrDefault("action", ""));
        if (assetId == null || action.isBlank()) {
            return R.fail("缺少资产或操作类型");
        }
        OaAsset asset = assetDao.selectOneById(assetId);
        if (asset == null) {
            return R.fail("资产不存在");
        }
        String receiver = body.get("receiver") == null ? "" : String.valueOf(body.get("receiver"));
        switch (action) {
            case "领用", "借用" -> {
                asset.setStatus(2);
                asset.setKeeperName(receiver.isBlank() ? userHelper.currentName() : receiver);
                asset.setKeeperId(userHelper.currentId());
            }
            case "归还" -> {
                asset.setStatus(1);
                asset.setKeeperId(null);
                asset.setKeeperName("");
            }
            case "维修" -> asset.setStatus(3);
            case "报废" -> asset.setStatus(4);
            case "盘点" -> {
                // 盘点仅记录结果，不改变资产状态
            }
            default -> {
                return R.fail("不支持的资产操作");
            }
        }
        assetDao.update(asset);

        OaAssetRecord record = new OaAssetRecord();
        record.setAssetId(assetId);
        record.setAction(action);
        record.setOperatorId(userHelper.currentId());
        record.setOperatorName(userHelper.currentName());
        record.setReceiver(receiver);
        record.setRemark(body.get("remark") == null ? "" : String.valueOf(body.get("remark")));
        record.setActionTime(LocalDateTime.now());
        record.setSys001(LocalDateTime.now());
        record.setSys005(1);
        recordDao.insert(record);
        return R.ok();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        recordDao.deleteByQuery(QueryWrapper.create().where(new QueryColumn("asset_id").eq(id)));
        return assetDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    /** 直线法折旧：月折旧额=(原值-残值)/使用月数，净值不低于残值 */
    private void fillDepreciation(OaAsset asset) {
        BigDecimal price = asset.getPrice() == null ? BigDecimal.ZERO : asset.getPrice();
        int life = asset.getUsefulLife() == null || asset.getUsefulLife() <= 0 ? 60 : asset.getUsefulLife();
        BigDecimal rate = asset.getResidualRate() == null ? new BigDecimal("5") : asset.getResidualRate();
        BigDecimal residual = price.multiply(rate)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
        BigDecimal depreciable = price.subtract(residual);
        BigDecimal monthly = depreciable.compareTo(BigDecimal.ZERO) <= 0
                ? BigDecimal.ZERO
                : depreciable.divide(BigDecimal.valueOf(life), 2, RoundingMode.HALF_UP);
        long months = asset.getPurchaseDate() == null ? 0
                : ChronoUnit.MONTHS.between(asset.getPurchaseDate(), LocalDate.now());
        long used = Math.max(0, Math.min(months, life));
        BigDecimal net = price.subtract(monthly.multiply(BigDecimal.valueOf(used)));
        if (net.compareTo(residual) < 0) {
            net = residual;
        }
        asset.setMonthlyDepreciation(monthly);
        asset.setNetValue(net.setScale(2, RoundingMode.HALF_UP));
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

    private String genNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
