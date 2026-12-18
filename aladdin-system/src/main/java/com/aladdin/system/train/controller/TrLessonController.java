package com.aladdin.system.train.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.train.dao.TrAttendanceDao;
import com.aladdin.system.train.dao.TrClassDao;
import com.aladdin.system.train.dao.TrEnrollDao;
import com.aladdin.system.train.dao.TrLessonLogDao;
import com.aladdin.system.train.dao.TrScheduleDao;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrAttendance;
import com.aladdin.system.train.entity.TrClass;
import com.aladdin.system.train.entity.TrEnroll;
import com.aladdin.system.train.entity.TrLessonLog;
import com.aladdin.system.train.entity.TrSchedule;
import com.aladdin.system.train.entity.TrUser;
import com.aladdin.system.train.service.TrLessonService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.aladdin.system.train.entity.table.TrEnrollTableDef.TR_ENROLL;
import static com.aladdin.system.train.entity.table.TrLessonLogTableDef.TR_LESSON_LOG;

/**
 * 培训系统-消课与课时流水
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/tr/lesson")
public class TrLessonController {

    private final TrLessonService lessonService;
    private final TrLessonLogDao trLessonLogDao;
    private final TrScheduleDao trScheduleDao;
    private final TrClassDao trClassDao;
    private final TrUserDao trUserDao;
    private final TrEnrollDao trEnrollDao;
    private final TrAttendanceDao trAttendanceDao;
    private final TrAuthHelper auth;
    private final EduAuditService auditService;

    public TrLessonController(TrLessonService lessonService, TrLessonLogDao trLessonLogDao,
                              TrScheduleDao trScheduleDao, TrClassDao trClassDao, TrUserDao trUserDao,
                              TrEnrollDao trEnrollDao, TrAttendanceDao trAttendanceDao,
                              TrAuthHelper auth, EduAuditService auditService) {
        this.lessonService = lessonService;
        this.trLessonLogDao = trLessonLogDao;
        this.trScheduleDao = trScheduleDao;
        this.trClassDao = trClassDao;
        this.trUserDao = trUserDao;
        this.trEnrollDao = trEnrollDao;
        this.trAttendanceDao = trAttendanceDao;
        this.auth = auth;
        this.auditService = auditService;
    }

    /** 按排课消课(可指定部分学员) */
    @PostMapping("/consume")
    public R<Map<String, Object>> consume(@RequestBody Map<String, Object> body) {
        auth.requireRole("teacher");
        Long scheduleId = body.get("scheduleId") == null ? null : Long.valueOf(String.valueOf(body.get("scheduleId")));
        if (scheduleId == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择排课");
        }
        TrSchedule schedule = trScheduleDao.selectOneById(scheduleId);
        if (schedule == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "排课不存在");
        }
        auth.requireClassAccess(schedule.getClassId());
        List<Long> studentIds = null;
        if (body.get("studentIds") instanceof List<?> raw) {
            studentIds = raw.stream().filter(Objects::nonNull)
                    .map(v -> Long.valueOf(String.valueOf(v))).collect(Collectors.toList());
        }
        Map<Long, Integer> attendance = new HashMap<>();
        if (body.get("attendance") instanceof List<?> rawList) {
            for (Object item : rawList) {
                if (item instanceof Map<?, ?> row) {
                    Object studentId = row.get("studentId");
                    Object status = row.get("status");
                    if (studentId != null && status != null) {
                        attendance.put(Long.valueOf(String.valueOf(studentId)),
                                Integer.valueOf(String.valueOf(status)));
                    }
                }
            }
        }
        Map<String, Object> result = lessonService.consume(scheduleId, studentIds, attendance, auth.currentUserId());
        auditService.record("tr", auth.currentUserId(), currentName(), "消课", "schedule", scheduleId,
                "到课扣课:" + result.get("consumed") + " 请假:" + result.get("leave")
                        + " 跳过:" + result.get("skipped") + " 过期:" + result.get("expired"));
        return R.ok("消课完成", result);
    }

    /** 消课弹窗名单：学员 + 已登记考勤状态 */
    @GetMapping("/attendance")
    public R<List<Map<String, Object>>> attendance(@RequestParam Long scheduleId) {
        auth.requireRole("teacher", "finance");
        TrSchedule schedule = trScheduleDao.selectOneById(scheduleId);
        if (schedule == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "排课不存在");
        }
        auth.requireClassAccess(schedule.getClassId());
        List<TrEnroll> enrolls = trEnrollDao.selectListByQuery(QueryWrapper.create()
                .where(TR_ENROLL.CLASS_ID.eq(schedule.getClassId()))
                .and(TR_ENROLL.STATUS.eq(1)));
        List<TrAttendance> records = trAttendanceDao.selectListByQuery(QueryWrapper.create()
                .where(new com.mybatisflex.core.query.QueryColumn("schedule_id").eq(scheduleId)));
        Map<Long, Integer> statusMap = records.stream().collect(Collectors.toMap(
                TrAttendance::getEnrollId, a -> a.getStatus() == null ? 1 : a.getStatus(), (a, b) -> a));
        List<Long> studentIds = enrolls.stream().map(TrEnroll::getStudentId).distinct().collect(Collectors.toList());
        Map<Long, String> nameMap = studentIds.isEmpty() ? Map.of()
                : trUserDao.selectListByIds(studentIds).stream()
                .collect(Collectors.toMap(TrUser::getId, TrUser::getRealName, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (TrEnroll enroll : enrolls) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("enrollId", enroll.getId());
            row.put("studentId", enroll.getStudentId());
            row.put("studentName", nameMap.getOrDefault(enroll.getStudentId(), ""));
            row.put("remainLessons", (enroll.getTotalLessons() == null ? 0 : enroll.getTotalLessons())
                    - (enroll.getUsedLessons() == null ? 0 : enroll.getUsedLessons()));
            row.put("status", statusMap.getOrDefault(enroll.getId(), 1));
            rows.add(row);
        }
        return R.ok(rows);
    }

    /** 人工调整课时(正数补录/赠送，负数纠错) */
    @PostMapping("/adjust")
    public R<Void> adjust(@RequestBody Map<String, Object> body) {
        auth.requireRole("teacher", "finance");
        Long enrollId = body.get("enrollId") == null ? null : Long.valueOf(String.valueOf(body.get("enrollId")));
        Integer delta = body.get("delta") == null ? null : Integer.valueOf(String.valueOf(body.get("delta")));
        if (enrollId == null || delta == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择学员并填写调整课时");
        }
        TrEnroll enroll = trEnrollDao.selectOneById(enrollId);
        if (enroll == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "课时账户不存在");
        }
        auth.requireClassAccess(enroll.getClassId());
        lessonService.adjust(enrollId, delta,
                body.get("remark") == null ? null : String.valueOf(body.get("remark")), auth.currentUserId());
        auditService.record("tr", auth.currentUserId(), currentName(), "调整课时", "enroll", enrollId,
                "变动:" + delta);
        return R.ok();
    }

    /** 课时流水台账 */
    @GetMapping("/logs")
    public R<PageResult<TrLessonLog>> logs(PageQuery pageQuery,
                                           @RequestParam(required = false) Long enrollId,
                                           @RequestParam(required = false) Long classId,
                                           @RequestParam(required = false) Long studentId,
                                           @RequestParam(required = false) Integer changeType) {
        auth.requireRole("teacher", "finance");
        QueryWrapper wrapper = QueryWrapper.create();
        if (enrollId != null) {
            wrapper.and(TR_LESSON_LOG.ENROLL_ID.eq(enrollId));
        }
        if (classId != null) {
            auth.requireClassAccess(classId);
            wrapper.and(TR_LESSON_LOG.CLASS_ID.eq(classId));
        } else {
            List<Long> scope = auth.accessibleClassIds();
            if (scope != null) {
                if (scope.isEmpty()) {
                    return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
                }
                wrapper.and(TR_LESSON_LOG.CLASS_ID.in(scope));
            }
        }
        if (studentId != null) {
            wrapper.and(TR_LESSON_LOG.STUDENT_ID.eq(studentId));
        }
        if (changeType != null) {
            wrapper.and(TR_LESSON_LOG.CHANGE_TYPE.eq(changeType));
        }
        wrapper.orderBy(TR_LESSON_LOG.ID, false);
        Page<TrLessonLog> page = trLessonLogDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillLogs(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 学员查看自己的课时流水 */
    @GetMapping("/my-logs")
    public R<List<TrLessonLog>> myLogs() {
        TrUser user = auth.currentUser();
        if (user == null || !"student".equals(user.getRole())) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "仅学员可查看自己的课时流水");
        }
        List<TrLessonLog> list = trLessonLogDao.selectListByQuery(QueryWrapper.create()
                .where(TR_LESSON_LOG.STUDENT_ID.eq(user.getId()))
                .orderBy(TR_LESSON_LOG.ID, false));
        fillLogs(list);
        return R.ok(list);
    }

    private String currentName() {
        TrUser user = auth.currentUser();
        return user == null ? "系统管理员" : user.getRealName();
    }

    private void fillLogs(List<TrLessonLog> logs) {        if (logs == null || logs.isEmpty()) {
            return;
        }
        List<Long> studentIds = logs.stream().map(TrLessonLog::getStudentId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> studentMap = studentIds.isEmpty() ? Map.of()
                : trUserDao.selectListByIds(studentIds).stream()
                .collect(Collectors.toMap(TrUser::getId, TrUser::getRealName, (a, b) -> a));
        List<Long> classIds = logs.stream().map(TrLessonLog::getClassId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> classMap = classIds.isEmpty() ? Map.of()
                : trClassDao.selectListByIds(classIds).stream()
                .collect(Collectors.toMap(TrClass::getId, TrClass::getName, (a, b) -> a));
        List<Long> lessonIds = logs.stream().map(TrLessonLog::getLessonId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, Integer> lessonNoMap = lessonIds.isEmpty() ? Map.of()
                : trScheduleDao.selectListByIds(lessonIds).stream()
                .filter(s -> s.getLessonNo() != null)
                .collect(Collectors.toMap(TrSchedule::getId, TrSchedule::getLessonNo, (a, b) -> a));
        logs.forEach(l -> {
            l.setStudentName(studentMap.get(l.getStudentId()));
            l.setClassName(classMap.get(l.getClassId()));
            l.setLessonNo(lessonNoMap.get(l.getLessonId()));
        });
    }
}
