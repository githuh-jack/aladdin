package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaAttendanceDao;
import com.aladdin.system.oa.dao.OaEmployeeDao;
import com.aladdin.system.oa.dao.OaLeaveDao;
import com.aladdin.system.oa.entity.OaEmployee;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 企业管理系统-员工入职/档案
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/oa/employee")
public class OaEmployeeController {

    private final OaEmployeeDao employeeDao;
    private final OaLeaveDao leaveDao;
    private final OaAttendanceDao attendanceDao;

    public OaEmployeeController(OaEmployeeDao employeeDao, OaLeaveDao leaveDao,
                                OaAttendanceDao attendanceDao) {
        this.employeeDao = employeeDao;
        this.leaveDao = leaveDao;
        this.attendanceDao = attendanceDao;
    }

    @GetMapping("/page")
    public R<PageResult<OaEmployee>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String deptName,
                                          @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("employee_no").like(keyword))
                    .or(new QueryColumn("phone").like(keyword))
                    .or(new QueryColumn("position").like(keyword)));
        }
        if (deptName != null && !deptName.isBlank()) {
            wrapper.and(new QueryColumn("dept_name").eq(deptName));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<OaEmployee> page = employeeDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 在职/试用期员工，供请假、签到选择 */
    @GetMapping("/list")
    public R<List<OaEmployee>> list() {
        return R.ok(employeeDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").in(0, 1))
                .orderBy(new QueryColumn("name"), true)));
    }

    @GetMapping("/{id}")
    public R<OaEmployee> detail(@PathVariable Long id) {
        OaEmployee employee = employeeDao.selectOneById(id);
        return employee == null ? R.fail("员工不存在") : R.ok(employee);
    }

    @PostMapping
    public R<Void> create(@RequestBody OaEmployee item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("员工姓名不能为空");
        }
        item.setId(null);
        item.setEmployeeNo(genNo());
        if (item.getEntryDate() == null) {
            item.setEntryDate(LocalDate.now());
        }
        if (item.getStatus() == null) {
            item.setStatus(0);
        }
        item.setLeaveDate(null);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return employeeDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody OaEmployee item) {
        if (item.getId() == null) {
            return R.fail("员工ID不能为空");
        }
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("员工姓名不能为空");
        }
        OaEmployee old = employeeDao.selectOneById(item.getId());
        if (old == null) {
            return R.fail("员工不存在");
        }
        item.setEmployeeNo(old.getEmployeeNo());
        return employeeDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /** 办理离职 */
    @PostMapping("/{id}/depart")
    public R<Void> depart(@PathVariable Long id) {
        OaEmployee employee = employeeDao.selectOneById(id);
        if (employee == null) {
            return R.fail("员工不存在");
        }
        if (employee.getStatus() != null && employee.getStatus() == 2) {
            return R.fail("该员工已离职");
        }
        employee.setStatus(2);
        employee.setLeaveDate(LocalDate.now());
        return employeeDao.update(employee) > 0 ? R.ok() : R.fail();
    }

    /** 离职员工重新入职 */
    @PostMapping("/{id}/reinstate")
    public R<Void> reinstate(@PathVariable Long id) {
        OaEmployee employee = employeeDao.selectOneById(id);
        if (employee == null) {
            return R.fail("员工不存在");
        }
        employee.setStatus(1);
        employee.setLeaveDate(null);
        employee.setEntryDate(LocalDate.now());
        return employeeDao.update(employee) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        Long leaveCount = leaveDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("employee_id").eq(id)));
        if (leaveCount != null && leaveCount > 0) {
            return R.fail("该员工存在请假记录，无法删除，可办理离职");
        }
        Long attendanceCount = attendanceDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("employee_id").eq(id)));
        if (attendanceCount != null && attendanceCount > 0) {
            return R.fail("该员工存在考勤记录，无法删除，可办理离职");
        }
        return employeeDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private String genNo() {
        return "YG" + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
