package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyParkingRecordDao;
import com.aladdin.system.property.entity.PropertyParkingRecord;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 物业管理-车辆进出
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/parking")
public class PropertyParkingController {

    private final PropertyParkingRecordDao recordDao;

    public PropertyParkingController(PropertyParkingRecordDao recordDao) {
        this.recordDao = recordDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyParkingRecord>> page(PageQuery pageQuery,
                                                     @RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) String vehicleType,
                                                     @RequestParam(required = false) Integer status,
                                                     @RequestParam(required = false) String date) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("plate_no").like(keyword)
                    .or(new QueryColumn("owner_name").like(keyword))
                    .or(new QueryColumn("room_no").like(keyword))
                    .or(new QueryColumn("parking_space").like(keyword)));
        }
        if (vehicleType != null && !vehicleType.isBlank()) {
            wrapper.and(new QueryColumn("vehicle_type").eq(vehicleType));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (date != null && !date.isBlank()) {
            wrapper.and(new QueryColumn("entry_time").like(date));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyParkingRecord> page = recordDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 车辆入场 */
    @PostMapping
    public R<Void> create(@RequestBody PropertyParkingRecord item) {
        if (item.getPlateNo() == null || item.getPlateNo().isBlank()) {
            return R.fail("车牌号不能为空");
        }
        item.setId(null);
        item.setPlateNo(item.getPlateNo().trim().toUpperCase());
        if (item.getEntryTime() == null) {
            item.setEntryTime(LocalDateTime.now());
        }
        item.setExitTime(null);
        item.setStatus(0);
        item.setAmount(BigDecimal.ZERO);
        item.setDurationMinutes(0);
        boolean monthly = "月租".equals(item.getVehicleType()) || "年租".equals(item.getVehicleType());
        item.setPayStatus(monthly ? 1 : 0);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return recordDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    /** 车辆离场并计算临时停车费 */
    @PostMapping("/{id}/exit")
    public R<Void> exit(@PathVariable Long id) {
        PropertyParkingRecord record = recordDao.selectOneById(id);
        if (record == null) {
            return R.fail("停车记录不存在");
        }
        if (record.getStatus() != null && record.getStatus() == 1) {
            return R.fail("车辆已离场");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime entryTime = record.getEntryTime() == null ? now : record.getEntryTime();
        long minutes = Math.max(1, Duration.between(entryTime, now).toMinutes());
        record.setDurationMinutes((int) minutes);
        record.setExitTime(now);
        record.setStatus(1);
        boolean monthly = "月租".equals(record.getVehicleType()) || "年租".equals(record.getVehicleType());
        if (monthly) {
            record.setAmount(BigDecimal.ZERO);
            record.setPayStatus(1);
        } else {
            long hours = (long) Math.ceil(minutes / 60.0);
            BigDecimal amount = BigDecimal.valueOf(hours * 5L).min(BigDecimal.valueOf(50));
            record.setAmount(amount);
            record.setPayStatus(0);
        }
        return recordDao.update(record) > 0 ? R.ok() : R.fail();
    }

    /** 停车费收取 */
    @PostMapping("/{id}/pay")
    public R<Void> pay(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        PropertyParkingRecord record = recordDao.selectOneById(id);
        if (record == null) {
            return R.fail("停车记录不存在");
        }
        if (record.getPayStatus() != null && record.getPayStatus() == 1) {
            return R.fail("该记录已缴费");
        }
        record.setPayStatus(1);
        record.setPayTime(LocalDateTime.now());
        record.setPayMethod(body == null || body.get("payMethod") == null ? "线下缴费" : body.get("payMethod"));
        return recordDao.update(record) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyParkingRecord item) {
        if (item.getId() == null) {
            return R.fail("记录ID不能为空");
        }
        if (item.getPlateNo() != null) {
            item.setPlateNo(item.getPlateNo().trim().toUpperCase());
        }
        if (item.getDurationMinutes() != null && item.getDurationMinutes() > 0) {
            long hours = (long) Math.ceil(item.getDurationMinutes() / 60.0);
            item.setAmount(BigDecimal.valueOf(hours * 5L).min(BigDecimal.valueOf(50)));
        }
        return recordDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        PropertyParkingRecord record = recordDao.selectOneById(id);
        if (record == null) {
            return R.fail("停车记录不存在");
        }
        if (record.getPayStatus() != null && record.getPayStatus() == 1) {
            return R.fail("已缴费记录不可删除");
        }
        return recordDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
