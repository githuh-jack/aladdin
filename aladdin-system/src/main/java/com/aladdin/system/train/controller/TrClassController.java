package com.aladdin.system.train.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.edu.service.EduMessageService;
import com.aladdin.system.train.dao.TrClassDao;
import com.aladdin.system.train.dao.TrCourseDao;
import com.aladdin.system.train.dao.TrEnrollDao;
import com.aladdin.system.train.dao.TrScheduleDao;
import com.aladdin.system.train.dao.TrUserDao;
import com.aladdin.system.train.entity.TrClass;
import com.aladdin.system.train.entity.TrCourse;
import com.aladdin.system.train.entity.TrEnroll;
import com.aladdin.system.train.entity.TrSchedule;
import com.aladdin.system.train.entity.TrUser;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.aladdin.system.train.entity.table.TrClassTableDef.TR_CLASS;
import static com.aladdin.system.train.entity.table.TrEnrollTableDef.TR_ENROLL;
import static com.aladdin.system.train.entity.table.TrScheduleTableDef.TR_SCHEDULE;

/**
 * 培训系统-开班与排课
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/tr")
public class TrClassController {

    private final TrClassDao trClassDao;
    private final TrCourseDao trCourseDao;
    private final TrScheduleDao trScheduleDao;
    private final TrEnrollDao trEnrollDao;
    private final TrUserDao trUserDao;
    private final TrAuthHelper auth;
    private final EduMessageService messageService;
    private final EduAuditService auditService;

    public TrClassController(TrClassDao trClassDao, TrCourseDao trCourseDao, TrScheduleDao trScheduleDao,
                             TrEnrollDao trEnrollDao, TrUserDao trUserDao, TrAuthHelper auth,
                             EduMessageService messageService, EduAuditService auditService) {
        this.trClassDao = trClassDao;
        this.trCourseDao = trCourseDao;
        this.trScheduleDao = trScheduleDao;
        this.trEnrollDao = trEnrollDao;
        this.trUserDao = trUserDao;
        this.auth = auth;
        this.messageService = messageService;
        this.auditService = auditService;
    }

    // ==================== 班级 ====================

    @GetMapping("/class/page")
    public R<PageResult<TrClass>> classPage(PageQuery pageQuery,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Long courseId,
                                            @RequestParam(required = false) Integer status) {
        auth.requireRole("teacher", "finance");
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(TR_CLASS.NAME.like(keyword));
        }
        if (courseId != null) {
            wrapper.and(TR_CLASS.COURSE_ID.eq(courseId));
        }
        if (status != null) {
            wrapper.and(TR_CLASS.STATUS.eq(status));
        }
        List<Long> scope = auth.accessibleClassIds();
        if (scope != null) {
            if (scope.isEmpty()) {
                return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
            }
            wrapper.and(TR_CLASS.ID.in(scope));
        }
        wrapper.orderBy(TR_CLASS.ID, false);
        Page<TrClass> page = trClassDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillClasses(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/class/list")
    public R<List<TrClass>> classList(@RequestParam(required = false) Integer status) {
        auth.requireLogin();
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.where(TR_CLASS.STATUS.eq(status));
        }
        List<Long> scope = auth.accessibleClassIds();
        if (scope != null) {
            if (scope.isEmpty()) {
                return R.ok(List.of());
            }
            wrapper.and(TR_CLASS.ID.in(scope));
        }
        wrapper.orderBy(TR_CLASS.ID, true);
        List<TrClass> list = trClassDao.selectListByQuery(wrapper);
        fillClasses(list);
        return R.ok(list);
    }

    @PostMapping("/class")
    public R<Void> saveClass(@RequestBody TrClass clazz) {
        auth.requireRole("teacher");
        if (clazz.getCourseId() == null || trCourseDao.selectOneById(clazz.getCourseId()) == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择有效课程");
        }
        if (clazz.getName() == null || clazz.getName().trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "班级名称不能为空");
        }
        clazz.setId(null);
        clazz.setName(clazz.getName().trim());
        if (!auth.isAdmin()) {
            TrUser teacher = auth.currentUser();
            clazz.setTeacherId(teacher == null ? null : teacher.getId());
        }
        clazz.setSys001(LocalDateTime.now());
        clazz.setSys005(1);
        if (clazz.getStatus() == null) {
            clazz.setStatus(1);
        }
        if (trClassDao.insert(clazz) <= 0) {
            return R.fail();
        }
        auditService.record("tr", auth.currentUserId(), currentName(), "新增班级", "class", clazz.getId(), clazz.getName());
        return R.ok();
    }

    @PostMapping("/class/edit")
    public R<Void> editClass(@RequestBody TrClass clazz) {
        auth.requireRole("teacher");
        if (clazz.getId() == null || trClassDao.selectOneById(clazz.getId()) == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(clazz.getId());
        if (!auth.isAdmin()) {
            clazz.setTeacherId(auth.currentUser().getId());
        }
        if (trClassDao.update(clazz) <= 0) {
            return R.fail();
        }
        auditService.record("tr", auth.currentUserId(), currentName(), "编辑班级", "class", clazz.getId(), clazz.getName());
        return R.ok();
    }

    @PostMapping("/class/remove/{id}")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> removeClass(@PathVariable Long id) {
        auth.requireRole("teacher");
        auth.requireClassAccess(id);
        Long enrolls = trEnrollDao.selectCountByQuery(QueryWrapper.create().where(TR_ENROLL.CLASS_ID.eq(id)));
        if (enrolls != null && enrolls > 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该班级已有报名学员，不能删除");
        }
        trScheduleDao.deleteByQuery(QueryWrapper.create().where(TR_SCHEDULE.CLASS_ID.eq(id)));
        boolean ok = trClassDao.deleteById(id) > 0;
        if (ok) {
            auditService.record("tr", auth.currentUserId(), currentName(), "删除班级", "class", id, "");
        }
        return ok ? R.ok() : R.fail();
    }

    private String currentName() {
        TrUser user = auth.currentUser();
        return user == null ? "系统管理员" : user.getRealName();
    }

    private void fillClasses(List<TrClass> classes) {
        if (classes == null || classes.isEmpty()) {
            return;
        }
        List<Long> courseIds = classes.stream().map(TrClass::getCourseId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> courseMap = courseIds.isEmpty() ? Map.of()
                : trCourseDao.selectListByIds(courseIds).stream()
                .collect(Collectors.toMap(TrCourse::getId, TrCourse::getName, (a, b) -> a));
        List<Long> teacherIds = classes.stream().map(TrClass::getTeacherId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> teacherMap = teacherIds.isEmpty() ? Map.of()
                : trUserDao.selectListByIds(teacherIds).stream()
                .collect(Collectors.toMap(TrUser::getId, TrUser::getRealName, (a, b) -> a));
        classes.forEach(c -> {
            c.setCourseName(courseMap.get(c.getCourseId()));
            c.setTeacherName(teacherMap.get(c.getTeacherId()));
            c.setEnrollCount(trEnrollDao.selectCountByQuery(QueryWrapper.create()
                    .where(TR_ENROLL.CLASS_ID.eq(c.getId())).and(TR_ENROLL.STATUS.eq(1))));
            c.setLessonCount(trScheduleDao.selectCountByQuery(QueryWrapper.create()
                    .where(TR_SCHEDULE.CLASS_ID.eq(c.getId()))));
        });
    }

    // ==================== 排课 ====================

    @GetMapping("/schedule/page")
    public R<PageResult<TrSchedule>> schedulePage(PageQuery pageQuery,
                                                  @RequestParam(required = false) Long classId,
                                                  @RequestParam(required = false) Integer status) {
        auth.requireRole("teacher", "finance");
        QueryWrapper wrapper = QueryWrapper.create();
        if (classId != null) {
            auth.requireClassAccess(classId);
            wrapper.and(TR_SCHEDULE.CLASS_ID.eq(classId));
        } else {
            List<Long> scope = auth.accessibleClassIds();
            if (scope != null) {
                if (scope.isEmpty()) {
                    return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
                }
                wrapper.and(TR_SCHEDULE.CLASS_ID.in(scope));
            }
        }
        if (status != null) {
            wrapper.and(TR_SCHEDULE.STATUS.eq(status));
        }
        wrapper.orderBy(TR_SCHEDULE.START_TIME, true).orderBy(TR_SCHEDULE.ID, true);
        Page<TrSchedule> page = trScheduleDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillSchedules(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/schedule/list")
    public R<List<TrSchedule>> scheduleList(@RequestParam(required = false) Long classId) {
        auth.requireLogin();
        QueryWrapper wrapper = QueryWrapper.create();
        if (classId != null) {
            auth.requireClassAccess(classId);
            wrapper.where(TR_SCHEDULE.CLASS_ID.eq(classId));
        } else {
            List<Long> scope = auth.accessibleClassIds();
            if (scope != null) {
                if (scope.isEmpty()) {
                    return R.ok(List.of());
                }
                wrapper.where(TR_SCHEDULE.CLASS_ID.in(scope));
            }
        }
        wrapper.orderBy(TR_SCHEDULE.LESSON_NO, true);
        List<TrSchedule> list = trScheduleDao.selectListByQuery(wrapper);
        fillSchedules(list);
        return R.ok(list);
    }

    @PostMapping("/schedule")
    public R<Void> saveSchedule(@RequestBody TrSchedule schedule) {
        auth.requireRole("teacher");
        if (schedule.getClassId() == null || trClassDao.selectOneById(schedule.getClassId()) == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择有效班级");
        }
        auth.requireClassAccess(schedule.getClassId());
        if (schedule.getLessonNo() == null) {
            Long count = trScheduleDao.selectCountByQuery(QueryWrapper.create()
                    .where(TR_SCHEDULE.CLASS_ID.eq(schedule.getClassId())));
            schedule.setLessonNo(count == null ? 1 : count.intValue() + 1);
        }
        Long duplicate = trScheduleDao.selectCountByQuery(QueryWrapper.create()
                .where(TR_SCHEDULE.CLASS_ID.eq(schedule.getClassId()))
                .and(TR_SCHEDULE.LESSON_NO.eq(schedule.getLessonNo())));
        if (duplicate != null && duplicate > 0) {
            return R.fail(GlobalErrorCode.DATA_DUPLICATE.getCode(), "该班级已存在相同学次");
        }
        String conflict = checkConflict(schedule, null);
        if (conflict != null) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), conflict);
        }
        schedule.setId(null);
        schedule.setStatus(0);
        schedule.setSys001(LocalDateTime.now());
        schedule.setSys005(1);
        if (trScheduleDao.insert(schedule) <= 0) {
            return R.fail();
        }
        TrClass clazz = trClassDao.selectOneById(schedule.getClassId());
        pushScheduleNotice("排课通知",
                (clazz == null ? "" : clazz.getName()) + " 新增第" + schedule.getLessonNo() + "次课："
                        + schedule.getStartTime(), schedule.getClassId(), "schedule", schedule.getId());
        auditService.record("tr", auth.currentUserId(), currentName(), "新增排课", "schedule", schedule.getId(),
                schedule.getStartTime() == null ? "" : schedule.getStartTime().toString());
        return R.ok();
    }

    /** 批量排课：按固定间隔生成多个学次 */
    @PostMapping("/schedule/batch")
    @Transactional(rollbackFor = Exception.class)
    public R<Map<String, Object>> batchSchedule(@RequestBody Map<String, Object> body) {
        auth.requireRole("teacher");
        Long classId = body.get("classId") == null ? null : Long.valueOf(String.valueOf(body.get("classId")));
        if (classId == null || trClassDao.selectOneById(classId) == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择有效班级");
        }
        auth.requireClassAccess(classId);
        int count = body.get("count") == null ? 4 : Integer.parseInt(String.valueOf(body.get("count")));
        int intervalDays = body.get("intervalDays") == null ? 7 : Integer.parseInt(String.valueOf(body.get("intervalDays")));
        if (count <= 0 || count > 60) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "排课数量需在1~60之间");
        }
        LocalDateTime start = parseTime(body.get("startTime"));
        LocalDateTime end = parseTime(body.get("endTime"));
        if (start == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请填写开始时间");
        }
        String room = body.get("room") == null ? "" : String.valueOf(body.get("room"));
        Long teacherId = body.get("teacherId") == null ? null : Long.valueOf(String.valueOf(body.get("teacherId")));
        Long maxNo = trScheduleDao.selectCountByQuery(QueryWrapper.create().where(TR_SCHEDULE.CLASS_ID.eq(classId)));
        int lessonNo = maxNo == null ? 1 : maxNo.intValue() + 1;
        int created = 0;
        int skipped = 0;
        for (int i = 0; i < count; i++) {
            TrSchedule item = new TrSchedule();
            item.setClassId(classId);
            item.setLessonNo(lessonNo);
            item.setStartTime(start.plusDays((long) intervalDays * i));
            item.setEndTime(end == null ? null : end.plusDays((long) intervalDays * i));
            item.setRoom(room);
            item.setTeacherId(teacherId);
            if (checkConflict(item, null) != null) {
                skipped++;
                lessonNo++;
                continue;
            }
            item.setStatus(0);
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            trScheduleDao.insert(item);
            created++;
            lessonNo++;
        }
        if (created > 0) {
            TrClass clazz = trClassDao.selectOneById(classId);
            pushScheduleNotice("批量排课通知",
                    (clazz == null ? "" : clazz.getName()) + " 新增 " + created + " 次课程，请查看课表。",
                    classId, "schedule", null);
        }
        auditService.record("tr", auth.currentUserId(), currentName(), "批量排课", "class", classId,
                "成功:" + created + " 冲突跳过:" + skipped);
        Map<String, Object> data = new java.util.HashMap<>();
        data.put("created", created);
        data.put("skipped", skipped);
        return R.ok(data);
    }

    @PostMapping("/schedule/edit")
    public R<Void> editSchedule(@RequestBody TrSchedule schedule) {
        auth.requireRole("teacher");
        TrSchedule db = trScheduleDao.selectOneById(schedule.getId());
        if (db == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(db.getClassId());
        if (schedule.getClassId() != null && !schedule.getClassId().equals(db.getClassId())) {
            auth.requireClassAccess(schedule.getClassId());
        }
        if (db.getStatus() != null && db.getStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该课时已消课，不能修改");
        }
        String conflict = checkConflict(schedule, schedule.getId());
        if (conflict != null) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), conflict);
        }
        schedule.setStatus(db.getStatus());
        if (trScheduleDao.update(schedule) <= 0) {
            return R.fail();
        }
        Long noticeClassId = schedule.getClassId() == null ? db.getClassId() : schedule.getClassId();
        pushScheduleNotice("调课通知",
                "第" + (schedule.getLessonNo() == null ? db.getLessonNo() : schedule.getLessonNo())
                        + "次课已调整，请查看最新课表。", noticeClassId, "schedule", schedule.getId());
        auditService.record("tr", auth.currentUserId(), currentName(), "调整排课", "schedule", schedule.getId(),
                schedule.getStartTime() == null ? "" : schedule.getStartTime().toString());
        return R.ok();
    }

    @PostMapping("/schedule/cancel/{id}")
    public R<Void> cancelSchedule(@PathVariable Long id) {
        auth.requireRole("teacher");
        TrSchedule schedule = trScheduleDao.selectOneById(id);
        if (schedule == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(schedule.getClassId());
        if (schedule.getStatus() != null && schedule.getStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该课时已消课，不能取消");
        }
        schedule.setStatus(2);
        if (trScheduleDao.update(schedule) <= 0) {
            return R.fail();
        }
        pushScheduleNotice("停课通知",
                "第" + schedule.getLessonNo() + "次课已取消，请留意后续安排。", schedule.getClassId(), "schedule", id);
        auditService.record("tr", auth.currentUserId(), currentName(), "取消排课", "schedule", id, "");
        return R.ok();
    }

    @PostMapping("/schedule/remove/{id}")
    public R<Void> removeSchedule(@PathVariable Long id) {
        auth.requireRole("teacher");
        TrSchedule schedule = trScheduleDao.selectOneById(id);
        if (schedule == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(schedule.getClassId());
        if (schedule.getStatus() != null && schedule.getStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该课时已消课，不能删除");
        }
        boolean ok = trScheduleDao.deleteById(id) > 0;
        if (ok) {
            auditService.record("tr", auth.currentUserId(), currentName(), "删除排课", "schedule", id, "");
        }
        return ok ? R.ok() : R.fail();
    }

    /** 教师/教室时间冲突校验，返回冲突提示；无冲突返回 null */
    private String checkConflict(TrSchedule schedule, Long excludeId) {
        if (schedule.getStartTime() == null || schedule.getEndTime() == null) {
            return null;
        }
        TrClass clazz = trClassDao.selectOneById(schedule.getClassId());
        Long teacherId = schedule.getTeacherId() != null ? schedule.getTeacherId()
                : (clazz == null ? null : clazz.getTeacherId());
        if (teacherId != null) {
            QueryWrapper wrapper = QueryWrapper.create()
                    .where(new com.mybatisflex.core.query.QueryColumn("teacher_id").eq(teacherId))
                    .and(new com.mybatisflex.core.query.QueryColumn("status").ne(2))
                    .and(new com.mybatisflex.core.query.QueryColumn("start_time").lt(schedule.getEndTime()))
                    .and(new com.mybatisflex.core.query.QueryColumn("end_time").gt(schedule.getStartTime()));
            if (excludeId != null) {
                wrapper.and(new com.mybatisflex.core.query.QueryColumn("id").ne(excludeId));
            }
            Long count = trScheduleDao.selectCountByQuery(wrapper);
            if (count != null && count > 0) {
                return "该老师在此时间段已有排课";
            }
        }
        if (schedule.getRoom() != null && !schedule.getRoom().trim().isEmpty()) {
            QueryWrapper wrapper = QueryWrapper.create()
                    .where(new com.mybatisflex.core.query.QueryColumn("room").eq(schedule.getRoom().trim()))
                    .and(new com.mybatisflex.core.query.QueryColumn("status").ne(2))
                    .and(new com.mybatisflex.core.query.QueryColumn("start_time").lt(schedule.getEndTime()))
                    .and(new com.mybatisflex.core.query.QueryColumn("end_time").gt(schedule.getStartTime()));
            if (excludeId != null) {
                wrapper.and(new com.mybatisflex.core.query.QueryColumn("id").ne(excludeId));
            }
            Long count = trScheduleDao.selectCountByQuery(wrapper);
            if (count != null && count > 0) {
                return "该教室在此时间段已被占用";
            }
        }
        return null;
    }

    private LocalDateTime parseTime(Object value) {
        if (value == null || String.valueOf(value).isEmpty()) {
            return null;
        }
        String text = String.valueOf(value).trim().replace('T', ' ');
        if (text.length() == 16) {
            text = text + ":00";
        }
        try {
            return LocalDateTime.parse(text, java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        } catch (Exception e) {
            return null;
        }
    }

    private void pushScheduleNotice(String title, String content, Long classId, String bizType, Long bizId) {
        messageService.push("tr", auth.currentUserId(), currentName(), "notice",
                title, content, bizType, bizId, 0L, "student", classId);
    }

    private void fillSchedules(List<TrSchedule> schedules) {
        if (schedules == null || schedules.isEmpty()) {
            return;
        }
        List<Long> classIds = schedules.stream().map(TrSchedule::getClassId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, TrClass> classMap = classIds.isEmpty() ? Map.of()
                : trClassDao.selectListByIds(classIds).stream()
                .collect(Collectors.toMap(TrClass::getId, c -> c, (a, b) -> a));
        List<Long> courseIds = classMap.values().stream().map(TrClass::getCourseId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> courseMap = courseIds.isEmpty() ? Map.of()
                : trCourseDao.selectListByIds(courseIds).stream()
                .collect(Collectors.toMap(TrCourse::getId, TrCourse::getName, (a, b) -> a));
        List<Long> teacherIds = schedules.stream().map(TrSchedule::getTeacherId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        classMap.values().forEach(c -> {
            if (c.getTeacherId() != null && !teacherIds.contains(c.getTeacherId())) {
                teacherIds.add(c.getTeacherId());
            }
        });
        Map<Long, String> teacherMap = teacherIds.isEmpty() ? Map.of()
                : trUserDao.selectListByIds(teacherIds).stream()
                .collect(Collectors.toMap(TrUser::getId, TrUser::getRealName, (a, b) -> a));
        schedules.forEach(s -> {
            TrClass clazz = classMap.get(s.getClassId());
            s.setClassName(clazz == null ? "" : clazz.getName());
            s.setCourseName(clazz == null ? "" : courseMap.getOrDefault(clazz.getCourseId(), ""));
            Long teacherId = s.getTeacherId() != null ? s.getTeacherId()
                    : (clazz == null ? null : clazz.getTeacherId());
            s.setTeacherName(teacherId == null ? "" : teacherMap.getOrDefault(teacherId, ""));
        });
    }
}
