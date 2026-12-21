package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaAttendanceDao;
import com.aladdin.system.oa.dao.OaEmployeeDao;
import com.aladdin.system.oa.entity.OaAttendance;
import com.aladdin.system.oa.entity.OaEmployee;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;

/**
 * 企业管理系统-员工签到
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/oa/attendance")
public class OaAttendanceController {

    private static final LocalTime WORK_START = LocalTime.of(9, 0);
    private static final LocalTime WORK_END = LocalTime.of(18, 0);

    private final OaAttendanceDao attendanceDao;
    private final OaEmployeeDao employeeDao;

    public OaAttendanceController(OaAttendanceDao attendanceDao, OaEmployeeDao employeeDao) {
        this.attendanceDao = attendanceDao;
        this.employeeDao = employeeDao;
    }

    @GetMapping("/page")
    public R<PageResult<OaAttendance>> page(PageQuery pageQuery,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String checkDate,
                                           @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("employee_name").like(keyword)
                    .or(new QueryColumn("dept_name").like(keyword)));
        }
        if (checkDate != null && !checkDate.isBlank()) {
            wrapper.and(new QueryColumn("check_date").eq(LocalDate.parse(checkDate)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("check_date"), false).orderBy(new QueryColumn("id"), false);
        Page<OaAttendance> page = attendanceDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 今日签到 */
    @PostMapping("/check-in")
    public R<Void> checkIn(@RequestBody Map<String, Object> body) {
        Long employeeId = body.get("employeeId") == null ? null : Long.valueOf(body.get("employeeId").toString());
        if (employeeId == null) {
            return R.fail("请选择签到员工");
        }
        OaEmployee employee = employeeDao.selectOneById(employeeId);
        if (employee == null || employee.getStatus() == null || employee.getStatus() == 2) {
            return R.fail("员工不存在或已离职");
        }
        LocalDate today = LocalDate.now();
        OaAttendance record = attendanceDao.selectOneByQuery(QueryWrapper.create()
                .where(new QueryColumn("employee_id").eq(employeeId))
                .and(new QueryColumn("check_date").eq(today)));
        LocalDateTime now = LocalDateTime.now();
        if (record != null) {
            if (record.getCheckInTime() != null) {
                return R.fail("今日已签到");
            }
        } else {
            record = new OaAttendance();
            record.setEmployeeId(employee.getId());
            record.setCheckDate(today);
            record.setSys001(now);
            record.setSys005(1);
        }
        record.setEmployeeName(employee.getName());
        record.setDeptName(employee.getDeptName());
        record.setCheckInTime(now);
        record.setSource("现场签到");
        record.setStatus(now.toLocalTime().isAfter(WORK_START) ? 1 : 0);
        return (record.getId() == null ? attendanceDao.insert(record) : attendanceDao.update(record)) > 0
                ? R.ok() : R.fail();
    }

    /** 签退 */
    @PostMapping("/{id}/check-out")
    public R<Void> checkOut(@PathVariable Long id) {
        OaAttendance record = attendanceDao.selectOneById(id);
        if (record == null) {
            return R.fail("考勤记录不存在");
        }
        if (record.getCheckInTime() == null) {
            return R.fail("尚未签到，无法签退");
        }
        if (record.getCheckOutTime() != null) {
            return R.fail("今日已签退");
        }
        LocalDateTime now = LocalDateTime.now();
        record.setCheckOutTime(now);
        record.setWorkHours(BigDecimal.valueOf(
                        Duration.between(record.getCheckInTime(), now).toMinutes())
                .divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP));
        boolean early = now.toLocalTime().isBefore(WORK_END);
        if (early && (record.getStatus() == null || record.getStatus() == 0)) {
            record.setStatus(2);
        }
        return attendanceDao.update(record) > 0 ? R.ok() : R.fail();
    }

    /** 新增补卡/考勤记录 */
    @PostMapping
    public R<Void> create(@RequestBody OaAttendance item) {
        if (item.getEmployeeId() == null) {
            return R.fail("请选择员工");
        }
        if (item.getCheckDate() == null) {
            return R.fail("请选择考勤日期");
        }
        OaEmployee employee = employeeDao.selectOneById(item.getEmployeeId());
        if (employee == null) {
            return R.fail("员工不存在");
        }
        Long exists = attendanceDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("employee_id").eq(item.getEmployeeId()))
                .and(new QueryColumn("check_date").eq(item.getCheckDate())));
        if (exists != null && exists > 0) {
            return R.fail("该员工当日已有考勤记录");
        }
        item.setId(null);
        item.setEmployeeName(employee.getName());
        item.setDeptName(employee.getDeptName());
        if (item.getStatus() == null) {
            item.setStatus(0);
        }
        item.setSource("补卡");
        calcWorkHours(item);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return attendanceDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody OaAttendance item) {
        if (item.getId() == null) {
            return R.fail("考勤记录ID不能为空");
        }
        if (item.getEmployeeId() != null) {
            OaEmployee employee = employeeDao.selectOneById(item.getEmployeeId());
            if (employee != null) {
                item.setEmployeeName(employee.getName());
                item.setDeptName(employee.getDeptName());
            }
        }
        calcWorkHours(item);
        return attendanceDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return attendanceDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private void calcWorkHours(OaAttendance item) {
        if (item.getCheckInTime() != null && item.getCheckOutTime() != null) {
            item.setWorkHours(BigDecimal.valueOf(
                            Duration.between(item.getCheckInTime(), item.getCheckOutTime()).toMinutes())
                    .divide(BigDecimal.valueOf(60), 1, RoundingMode.HALF_UP));
        }
    }
}
