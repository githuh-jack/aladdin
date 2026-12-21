package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyFeeDao;
import com.aladdin.system.property.dao.PropertyOwnerDao;
import com.aladdin.system.property.dao.PropertyRoomDao;
import com.aladdin.system.property.entity.PropertyFee;
import com.aladdin.system.property.entity.PropertyOwner;
import com.aladdin.system.property.entity.PropertyRoom;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 物业管理-费用账单
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/fee")
public class PropertyFeeController {

    private final PropertyFeeDao feeDao;
    private final PropertyOwnerDao ownerDao;
    private final PropertyRoomDao roomDao;

    public PropertyFeeController(PropertyFeeDao feeDao, PropertyOwnerDao ownerDao, PropertyRoomDao roomDao) {
        this.feeDao = feeDao;
        this.ownerDao = ownerDao;
        this.roomDao = roomDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyFee>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Integer status,
                                          @RequestParam(required = false) String feeType,
                                          @RequestParam(required = false) String period,
                                          @RequestParam(required = false) String projectName) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("bill_no").like(keyword)
                    .or(new QueryColumn("owner_name").like(keyword))
                    .or(new QueryColumn("room_no").like(keyword))
                    .or(new QueryColumn("project_name").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (feeType != null && !feeType.isBlank()) {
            wrapper.and(new QueryColumn("fee_type").eq(feeType));
        }
        if (period != null && !period.isBlank()) {
            wrapper.and(new QueryColumn("period").eq(period));
        }
        if (projectName != null && !projectName.isBlank()) {
            wrapper.and(new QueryColumn("project_name").eq(projectName));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyFee> page = feeDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    public R<Void> create(@RequestBody PropertyFee item) {
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        item.setId(null);
        item.setBillNo(genNo());
        fillOwner(item);
        item.setStatus(0);
        if (item.getPeriod() == null || item.getPeriod().isBlank()) {
            item.setPeriod(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM")));
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return feeDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyFee item) {
        if (item.getId() == null) {
            return R.fail("账单ID不能为空");
        }
        PropertyFee old = feeDao.selectOneById(item.getId());
        if (old == null) {
            return R.fail("账单不存在");
        }
        if (old.getStatus() != null && (old.getStatus() == 1 || old.getStatus() == 3)) {
            return R.fail("已缴费/已退费账单不可修改");
        }
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        fillOwner(item);
        return feeDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /**
     * 按账期批量生成物业费：以已入住房屋面积为基准，单价 × 面积
     * 可选按项目过滤，不同项目可使用各自单价
     */
    @PostMapping("/generate")
    @Transactional(rollbackFor = Exception.class)
    public R<Map<String, Object>> generate(@RequestBody Map<String, Object> body) {
        String period = body.get("period") == null || body.get("period").toString().isBlank()
                ? YearMonth.now().toString() : body.get("period").toString();
        try {
            YearMonth.parse(period);
        } catch (Exception e) {
            return R.fail("账期格式应为 yyyy-MM");
        }
        BigDecimal unitPrice;
        try {
            unitPrice = new BigDecimal(body.get("unitPrice").toString());
        } catch (Exception e) {
            return R.fail("请填写有效的单价");
        }
        if (unitPrice.compareTo(BigDecimal.ZERO) <= 0) {
            return R.fail("单价必须大于0");
        }
        String projectName = body.get("projectName") == null
                ? null : String.valueOf(body.get("projectName")).trim();
        QueryWrapper roomQuery = QueryWrapper.create().and(new QueryColumn("status").eq(2));
        if (projectName != null && !projectName.isBlank()) {
            roomQuery.and(new QueryColumn("project_name").eq(projectName));
        }
        List<PropertyRoom> rooms = roomDao.selectListByQuery(roomQuery);
        int generated = 0;
        int skipped = 0;
        for (PropertyRoom room : rooms) {
            if (room.getArea() == null || room.getArea().compareTo(BigDecimal.ZERO) <= 0) {
                skipped++;
                continue;
            }
            Long exists = feeDao.selectCountByQuery(QueryWrapper.create()
                    .and(new QueryColumn("room_no").eq(room.getRoomNo()))
                    .and(new QueryColumn("building_name").eq(room.getBuildingName()))
                    .and(new QueryColumn("period").eq(period))
                    .and(new QueryColumn("fee_type").eq("物业费")));
            if (exists != null && exists > 0) {
                skipped++;
                continue;
            }
            PropertyOwner owner = ownerDao.selectOneByQuery(QueryWrapper.create()
                    .and(new QueryColumn("building_id").eq(room.getBuildingId()))
                    .and(new QueryColumn("room_no").eq(room.getRoomNo()))
                    .and(new QueryColumn("status").eq(1))
                    .limit(1));
            if (owner == null) {
                skipped++;
                continue;
            }
            PropertyFee fee = new PropertyFee();
            fee.setBillNo(genNo());
            fee.setOwnerId(owner.getId());
            fee.setOwnerName(owner.getName());
            fee.setProjectName(room.getProjectName());
            fee.setBuildingName(room.getBuildingName());
            fee.setRoomNo(room.getRoomNo());
            fee.setFeeType("物业费");
            fee.setAmount(room.getArea().multiply(unitPrice).setScale(2, RoundingMode.HALF_UP));
            fee.setPeriod(period);
            fee.setStatus(0);
            fee.setRemark("系统批量生成");
            fee.setSys001(LocalDateTime.now());
            fee.setSys005(1);
            if (feeDao.insert(fee) > 0) {
                generated++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("generated", generated);
        result.put("skipped", skipped);
        return R.ok(result);
    }

    /** 缴费：待缴费/已逾期账单可登记缴费，逾期账单自动计算滞纳金 */
    @PostMapping("/{id}/pay")
    public R<Void> pay(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        PropertyFee fee = feeDao.selectOneById(id);
        if (fee == null) {
            return R.fail("账单不存在");
        }
        if (fee.getStatus() != null && fee.getStatus() == 1) {
            return R.fail("该账单已缴费");
        }
        if (fee.getStatus() != null && fee.getStatus() == 3) {
            return R.fail("该账单已退费");
        }
        if (fee.getStatus() != null && fee.getStatus() == 2) {
            fee.setLateFee(calcLateFee(fee));
        }
        fee.setStatus(1);
        fee.setPayTime(LocalDateTime.now());
        fee.setPayMethod(body == null ? "线下缴费" : body.getOrDefault("payMethod", "线下缴费"));
        return feeDao.update(fee) > 0 ? R.ok() : R.fail();
    }

    /** 退费：已缴费账单登记退费，记录退费金额与原因 */
    @PostMapping("/{id}/refund")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> refund(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        PropertyFee fee = feeDao.selectOneById(id);
        if (fee == null) {
            return R.fail("账单不存在");
        }
        if (fee.getStatus() == null || fee.getStatus() != 1) {
            return R.fail("仅已缴费账单可以退费");
        }
        BigDecimal paid = (fee.getAmount() == null ? BigDecimal.ZERO : fee.getAmount())
                .add(fee.getLateFee() == null ? BigDecimal.ZERO : fee.getLateFee());
        BigDecimal refundAmount = paid;
        if (body != null && body.get("refundAmount") != null && !body.get("refundAmount").isBlank()) {
            try {
                refundAmount = new BigDecimal(body.get("refundAmount").trim());
            } catch (NumberFormatException e) {
                return R.fail("退费金额格式不正确");
            }
        }
        if (refundAmount.compareTo(BigDecimal.ZERO) <= 0 || refundAmount.compareTo(paid) > 0) {
            return R.fail("退费金额需大于0且不超过实缴金额");
        }
        fee.setStatus(3);
        fee.setRefundAmount(refundAmount);
        fee.setRefundTime(LocalDateTime.now());
        fee.setRefundRemark(body == null ? "" : body.getOrDefault("refundRemark", ""));
        return feeDao.update(fee) > 0 ? R.ok() : R.fail();
    }

    /** 滞纳金：逾期天数 × 日费率(0.05%) × 欠费金额 */
    private BigDecimal calcLateFee(PropertyFee fee) {
        if (fee.getAmount() == null || fee.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO;
        }
        LocalDate dueDate;
        try {
            dueDate = YearMonth.parse(fee.getPeriod()).atEndOfMonth();
        } catch (Exception e) {
            dueDate = LocalDate.now();
        }
        long overdueDays = java.time.temporal.ChronoUnit.DAYS.between(dueDate, LocalDate.now());
        if (overdueDays <= 0) {
            return BigDecimal.ZERO;
        }
        return fee.getAmount()
                .multiply(new BigDecimal("0.0005"))
                .multiply(BigDecimal.valueOf(overdueDays))
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** 标记逾期 */
    @PostMapping("/{id}/overdue")
    public R<Void> overdue(@PathVariable Long id) {
        PropertyFee fee = feeDao.selectOneById(id);
        if (fee == null) {
            return R.fail("账单不存在");
        }
        if (fee.getStatus() != null && fee.getStatus() == 1) {
            return R.fail("该账单已缴费，无法标记逾期");
        }
        fee.setStatus(2);
        return feeDao.update(fee) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        PropertyFee fee = feeDao.selectOneById(id);
        if (fee == null) {
            return R.fail("账单不存在");
        }
        if (fee.getStatus() != null && (fee.getStatus() == 1 || fee.getStatus() == 3)) {
            return R.fail("已缴费/已退费账单不可删除");
        }
        return feeDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private R<Void> validate(PropertyFee item) {
        if (item.getOwnerId() == null) {
            return R.fail("请选择业主");
        }
        if (item.getFeeType() == null || item.getFeeType().isBlank()) {
            return R.fail("请选择费用类型");
        }
        if (item.getAmount() == null || item.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            return R.fail("费用金额必须大于0");
        }
        return null;
    }

    private void fillOwner(PropertyFee item) {
        if (item.getOwnerId() == null) {
            return;
        }
        PropertyOwner owner = ownerDao.selectOneById(item.getOwnerId());
        if (owner == null) {
            return;
        }
        if (item.getOwnerName() == null || item.getOwnerName().isBlank()) {
            item.setOwnerName(owner.getName());
        }
        if (item.getProjectName() == null || item.getProjectName().isBlank()) {
            item.setProjectName(owner.getProjectName());
        }
        if (item.getBuildingName() == null || item.getBuildingName().isBlank()) {
            item.setBuildingName(owner.getBuildingName());
        }
        if (item.getRoomNo() == null || item.getRoomNo().isBlank()) {
            item.setRoomNo(owner.getRoomNo());
        }
    }

    private String genNo() {
        return "ZD" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }
}
