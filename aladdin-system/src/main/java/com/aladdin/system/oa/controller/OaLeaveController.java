package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaAttendanceDao;
import com.aladdin.system.oa.dao.OaEmployeeDao;
import com.aladdin.system.oa.dao.OaLeaveDao;
import com.aladdin.system.oa.entity.OaAttendance;
import com.aladdin.system.oa.entity.OaEmployee;
import com.aladdin.system.oa.entity.OaLeave;
import com.aladdin.system.support.SysUserHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 企业管理系统-请假管理
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/oa/leave")
public class OaLeaveController {

    private final OaLeaveDao leaveDao;
    private final OaEmployeeDao employeeDao;
    private final OaAttendanceDao attendanceDao;
    private final SysUserHelper userHelper;

    public OaLeaveController(OaLeaveDao leaveDao, OaEmployeeDao employeeDao,
                             OaAttendanceDao attendanceDao, SysUserHelper userHelper) {
        this.leaveDao = leaveDao;
        this.employeeDao = employeeDao;
        this.attendanceDao = attendanceDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<OaLeave>> page(PageQuery pageQuery,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) Integer status,
                                       @RequestParam(required = false) String leaveType) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("leave_no").like(keyword)
                    .or(new QueryColumn("employee_name").like(keyword))
                    .or(new QueryColumn("reason").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (leaveType != null && !leaveType.isBlank()) {
            wrapper.and(new QueryColumn("leave_type").eq(leaveType));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<OaLeave> page = leaveDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    public R<Void> create(@RequestBody OaLeave item) {
        if (item.getEmployeeId() == null) {
            return R.fail("请选择请假员工");
        }
        if (item.getStartTime() == null || item.getEndTime() == null) {
            return R.fail("请填写请假起止时间");
        }
        if (item.getEndTime().isBefore(item.getStartTime())) {
            return R.fail("结束时间不能早于开始时间");
        }
        OaEmployee employee = employeeDao.selectOneById(item.getEmployeeId());
        if (employee == null) {
            return R.fail("员工不存在");
        }
        Long overlap = leaveDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("employee_id").eq(item.getEmployeeId()))
                .and(new QueryColumn("status").ne(2))
                .and(new QueryColumn("start_time").le(item.getEndTime()))
                .and(new QueryColumn("end_time").ge(item.getStartTime())));
        if (overlap != null && overlap > 0) {
            return R.fail("该员工请假时间与已有申请重叠");
        }
        item.setId(null);
        item.setLeaveNo(genNo());
        item.setEmployeeName(employee.getName());
        item.setDeptName(employee.getDeptName());
        if (item.getDays() == null || item.getDays().compareTo(BigDecimal.ZERO) <= 0) {
            long minutes = Duration.between(item.getStartTime(), item.getEndTime()).toMinutes();
            BigDecimal days = BigDecimal.valueOf(minutes)
                    .divide(BigDecimal.valueOf(60 * 8), 1, RoundingMode.HALF_UP);
            item.setDays(days.compareTo(BigDecimal.ZERO) <= 0 ? BigDecimal.valueOf(0.5) : days);
        }
        item.setStatus(0);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return leaveDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    /** 审批通过：同步写入请假期间的考勤记录 */
    @PostMapping("/{id}/approve")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> approve(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        OaLeave leave = leaveDao.selectOneById(id);
        if (leave == null) {
            return R.fail("请假申请不存在");
        }
        if (leave.getStatus() != null && leave.getStatus() != 0) {
            return R.fail("当前申请已处理");
        }
        leave.setStatus(1);
        leave.setApprover(userHelper.currentName());
        leave.setApproveTime(LocalDateTime.now());
        if (body != null && body.get("approveRemark") != null) {
            leave.setApproveRemark(body.get("approveRemark"));
        }
        if (leaveDao.update(leave) <= 0) {
            return R.fail();
        }
        syncAttendance(leave);
        return R.ok();
    }

    /**
     * 请假通过后联动考勤：请假区间内的工作日写入/更新为"请假"状态
     */
    private void syncAttendance(OaLeave leave) {
        if (leave.getStartTime() == null || leave.getEndTime() == null) {
            return;
        }
        String remark = "请假：" + (leave.getLeaveType() == null ? "" : leave.getLeaveType())
                + " " + (leave.getLeaveNo() == null ? "" : leave.getLeaveNo());
        LocalDate end = leave.getEndTime().toLocalDate();
        for (LocalDate date = leave.getStartTime().toLocalDate(); !date.isAfter(end); date = date.plusDays(1)) {
            if (date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            OaAttendance record = attendanceDao.selectOneByQuery(QueryWrapper.create()
                    .where(new QueryColumn("employee_id").eq(leave.getEmployeeId()))
                    .and(new QueryColumn("check_date").eq(date)));
            if (record == null) {
                record = new OaAttendance();
                record.setEmployeeId(leave.getEmployeeId());
                record.setEmployeeName(leave.getEmployeeName());
                record.setDeptName(leave.getDeptName());
                record.setCheckDate(date);
                record.setStatus(4);
                record.setWorkHours(BigDecimal.ZERO);
                record.setSource("请假联动");
                record.setRemark(remark);
                record.setSys001(LocalDateTime.now());
                record.setSys005(1);
                attendanceDao.insert(record);
            } else {
                record.setStatus(4);
                record.setRemark(remark);
                record.setSys002(LocalDateTime.now());
                attendanceDao.update(record);
            }
        }
    }

    /** 审批驳回 */
    @PostMapping("/{id}/reject")
    public R<Void> reject(@PathVariable Long id, @RequestBody Map<String, String> body) {
        OaLeave leave = leaveDao.selectOneById(id);
        if (leave == null) {
            return R.fail("请假申请不存在");
        }
        if (leave.getStatus() != null && leave.getStatus() != 0) {
            return R.fail("当前申请已处理");
        }
        leave.setStatus(2);
        leave.setApprover(userHelper.currentName());
        leave.setApproveTime(LocalDateTime.now());
        leave.setApproveRemark(body == null ? "" : body.getOrDefault("approveRemark", ""));
        return leaveDao.update(leave) > 0 ? R.ok() : R.fail();
    }

    /** 撤销申请 */
    @PostMapping("/{id}/cancel")
    public R<Void> cancel(@PathVariable Long id) {
        OaLeave leave = leaveDao.selectOneById(id);
        if (leave == null) {
            return R.fail("请假申请不存在");
        }
        if (leave.getStatus() == null || leave.getStatus() != 0) {
            return R.fail("仅待审批申请可以撤销");
        }
        leave.setStatus(3);
        return leaveDao.update(leave) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return leaveDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private String genNo() {
        return "QJ" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
