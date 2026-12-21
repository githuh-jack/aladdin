package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyParkingFeeDao;
import com.aladdin.system.property.entity.PropertyParkingFee;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 物业管理-停车费用（月租/年租/临时）
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/parking-fee")
public class PropertyParkingFeeController {

    private final PropertyParkingFeeDao feeDao;

    public PropertyParkingFeeController(PropertyParkingFeeDao feeDao) {
        this.feeDao = feeDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyParkingFee>> page(PageQuery pageQuery,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String feeType,
                                                  @RequestParam(required = false) Integer status,
                                                  @RequestParam(required = false) Boolean expiring) {
        PropertyParkingFee expired = new PropertyParkingFee();
        expired.setStatus(2);
        feeDao.updateByQuery(expired, QueryWrapper.create()
                .and(new QueryColumn("status").eq(0))
                .and(new QueryColumn("end_date").lt(LocalDate.now())));
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("fee_no").like(keyword)
                    .or(new QueryColumn("plate_no").like(keyword))
                    .or(new QueryColumn("owner_name").like(keyword))
                    .or(new QueryColumn("parking_space").like(keyword)));
        }
        if (feeType != null && !feeType.isBlank()) {
            wrapper.and(new QueryColumn("fee_type").eq(feeType));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (Boolean.TRUE.equals(expiring)) {
            wrapper.and(new QueryColumn("status").eq(0))
                    .and(new QueryColumn("end_date").ge(LocalDate.now()))
                    .and(new QueryColumn("end_date").le(LocalDate.now().plusDays(7)))
                    .and(new QueryColumn("fee_type").in("月租", "年租"));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyParkingFee> page = feeDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    public R<Void> create(@RequestBody PropertyParkingFee item) {
        if (item.getPlateNo() == null || item.getPlateNo().isBlank()) {
            return R.fail("车牌号不能为空");
        }
        if (item.getFeeType() == null || item.getFeeType().isBlank()) {
            return R.fail("请选择停车类型");
        }
        item.setId(null);
        item.setFeeNo(genNo());
        item.setPlateNo(item.getPlateNo().trim().toUpperCase());
        if (item.getStartDate() == null) {
            item.setStartDate(LocalDate.now());
        }
        if (item.getEndDate() == null) {
            if ("年租".equals(item.getFeeType())) {
                item.setEndDate(item.getStartDate().plusYears(1).minusDays(1));
            } else if ("月租".equals(item.getFeeType())) {
                item.setEndDate(item.getStartDate().plusMonths(1).minusDays(1));
            } else {
                item.setEndDate(item.getStartDate());
            }
        }
        if (item.getStatus() == null) {
            item.setStatus(0);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return feeDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/{id}/pay")
    public R<Void> pay(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        PropertyParkingFee fee = feeDao.selectOneById(id);
        if (fee == null) {
            return R.fail("停车费记录不存在");
        }
        if (fee.getStatus() != null && fee.getStatus() == 1) {
            return R.fail("该费用已缴纳");
        }
        fee.setStatus(1);
        fee.setPayTime(LocalDateTime.now());
        fee.setPayMethod(body == null || body.get("payMethod") == null ? "线下缴费" : body.get("payMethod"));
        return feeDao.update(fee) > 0 ? R.ok() : R.fail();
    }

    /** 续费：月租/年租按原到期日顺延，生成新的待缴费记录 */
    @PostMapping("/{id}/renew")
    public R<Void> renew(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        PropertyParkingFee old = feeDao.selectOneById(id);
        if (old == null) {
            return R.fail("停车费记录不存在");
        }
        if (!"月租".equals(old.getFeeType()) && !"年租".equals(old.getFeeType())) {
            return R.fail("仅月租/年租停车费支持续费");
        }
        LocalDate today = LocalDate.now();
        LocalDate newStart = old.getEndDate() == null ? today : old.getEndDate().plusDays(1);
        if (newStart.isBefore(today)) {
            newStart = today;
        }
        LocalDate newEnd;
        if (body != null && body.get("endDate") != null && !String.valueOf(body.get("endDate")).isBlank()) {
            try {
                newEnd = LocalDate.parse(String.valueOf(body.get("endDate")).trim());
            } catch (Exception e) {
                return R.fail("结束日期格式应为 yyyy-MM-dd");
            }
        } else {
            newEnd = "年租".equals(old.getFeeType())
                    ? newStart.plusYears(1).minusDays(1)
                    : newStart.plusMonths(1).minusDays(1);
        }
        if (newEnd.isBefore(newStart)) {
            return R.fail("结束日期不能早于开始日期");
        }
        PropertyParkingFee renewal = new PropertyParkingFee();
        renewal.setFeeNo(genNo());
        renewal.setPlateNo(old.getPlateNo());
        renewal.setOwnerName(old.getOwnerName());
        renewal.setRoomNo(old.getRoomNo());
        renewal.setParkingSpace(old.getParkingSpace());
        renewal.setFeeType(old.getFeeType());
        renewal.setAmount(old.getAmount());
        if (body != null && body.get("amount") != null && !String.valueOf(body.get("amount")).isBlank()) {
            try {
                renewal.setAmount(new BigDecimal(String.valueOf(body.get("amount"))));
            } catch (NumberFormatException e) {
                return R.fail("金额格式不正确");
            }
        }
        renewal.setStartDate(newStart);
        renewal.setEndDate(newEnd);
        renewal.setStatus(0);
        renewal.setRemark("由 " + old.getFeeNo() + " 续费");
        renewal.setSys001(LocalDateTime.now());
        renewal.setSys005(1);
        return feeDao.insert(renewal) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyParkingFee item) {
        if (item.getId() == null) {
            return R.fail("记录ID不能为空");
        }
        if (item.getPlateNo() != null) {
            item.setPlateNo(item.getPlateNo().trim().toUpperCase());
        }
        return feeDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        PropertyParkingFee fee = feeDao.selectOneById(id);
        if (fee == null) {
            return R.fail("停车费记录不存在");
        }
        if (fee.getStatus() != null && fee.getStatus() == 1) {
            return R.fail("已缴费记录不可删除");
        }
        return feeDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private String genNo() {
        return "TC" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
