package com.aladdin.system.grade.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.grade.dao.GsClassDao;
import com.aladdin.system.grade.dao.GsClassTeacherDao;
import com.aladdin.system.grade.dao.GsScoreDao;
import com.aladdin.system.grade.dao.GsSubjectDao;
import com.aladdin.system.grade.dao.GsUserDao;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.grade.entity.GsClass;
import com.aladdin.system.grade.entity.GsClassTeacher;
import com.aladdin.system.grade.entity.GsSubject;
import com.aladdin.system.grade.entity.GsUser;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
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

import static com.aladdin.system.grade.entity.table.GsClassTableDef.GS_CLASS;
import static com.aladdin.system.grade.entity.table.GsClassTeacherTableDef.GS_CLASS_TEACHER;
import static com.aladdin.system.grade.entity.table.GsScoreTableDef.GS_SCORE;
import static com.aladdin.system.grade.entity.table.GsSubjectTableDef.GS_SUBJECT;
import static com.aladdin.system.grade.entity.table.GsUserTableDef.GS_USER;

/**
 * 成绩系统-基础资料(班级/科目/师生账号)
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/gs")
public class GsOrgController {

    private final GsClassDao gsClassDao;
    private final GsClassTeacherDao gsClassTeacherDao;
    private final GsSubjectDao gsSubjectDao;
    private final GsUserDao gsUserDao;
    private final GsScoreDao gsScoreDao;
    private final PasswordEncoder passwordEncoder;
    private final GsAuthHelper auth;
    private final EduAuditService auditService;

    public GsOrgController(GsClassDao gsClassDao, GsClassTeacherDao gsClassTeacherDao,
                           GsSubjectDao gsSubjectDao, GsUserDao gsUserDao,
                           GsScoreDao gsScoreDao, PasswordEncoder passwordEncoder,
                           GsAuthHelper auth, EduAuditService auditService) {
        this.gsClassDao = gsClassDao;
        this.gsClassTeacherDao = gsClassTeacherDao;
        this.gsSubjectDao = gsSubjectDao;
        this.gsUserDao = gsUserDao;
        this.gsScoreDao = gsScoreDao;
        this.passwordEncoder = passwordEncoder;
        this.auth = auth;
        this.auditService = auditService;
    }

    // ==================== 班级 ====================

    @GetMapping("/class/page")
    public R<PageResult<GsClass>> classPage(PageQuery pageQuery,
                                            @RequestParam(required = false) String keyword) {
        auth.requireLogin();
        QueryWrapper wrapper = QueryWrapper.create();
        List<Long> scope = auth.accessibleClassIds();
        if (scope != null) {
            if (scope.isEmpty()) {
                return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
            }
            wrapper.and(GS_CLASS.ID.in(scope));
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(GS_CLASS.NAME.like(keyword).or(GS_CLASS.GRADE_YEAR.like(keyword)));
        }
        wrapper.orderBy(GS_CLASS.SORT, true).orderBy(GS_CLASS.ID, false);
        Page<GsClass> page = gsClassDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillClasses(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/class/list")
    public R<List<GsClass>> classList() {
        auth.requireLogin();
        QueryWrapper wrapper = QueryWrapper.create().where(GS_CLASS.STATUS.eq(1));
        List<Long> scope = auth.accessibleClassIds();
        if (scope != null) {
            if (scope.isEmpty()) {
                return R.ok(List.of());
            }
            wrapper.and(GS_CLASS.ID.in(scope));
        }
        List<GsClass> list = gsClassDao.selectListByQuery(wrapper.orderBy(GS_CLASS.SORT, true));
        fillClasses(list);
        return R.ok(list);
    }

    @PostMapping("/class")
    public R<Void> saveClass(@RequestBody GsClass clazz) {
        auth.requireAdmin();
        if (clazz.getName() == null || clazz.getName().trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "班级名称不能为空");
        }
        clazz.setId(null);
        clazz.setName(clazz.getName().trim());
        clazz.setSys001(LocalDateTime.now());
        clazz.setSys005(1);
        if (clazz.getStatus() == null) {
            clazz.setStatus(1);
        }
        if (gsClassDao.insert(clazz) <= 0) {
            return R.fail();
        }
        saveClassTeachers(clazz);
        auditService.record("gs", auth.currentUserId(), currentName(), "新增班级", "class", clazz.getId(), clazz.getName());
        return R.ok();
    }

    @PostMapping("/class/edit")
    public R<Void> editClass(@RequestBody GsClass clazz) {
        auth.requireAdmin();
        if (clazz.getId() == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST);
        }
        if (gsClassDao.update(clazz) <= 0) {
            return R.fail();
        }
        if (clazz.getTeacherIds() != null) {
            saveClassTeachers(clazz);
        }
        auditService.record("gs", auth.currentUserId(), currentName(), "编辑班级", "class", clazz.getId(), clazz.getName());
        return R.ok();
    }

    @PostMapping("/class/remove/{id}")
    public R<Void> removeClass(@PathVariable Long id) {
        auth.requireAdmin();
        Long students = gsUserDao.selectCountByQuery(QueryWrapper.create().where(GS_USER.CLASS_ID.eq(id)));
        if (students != null && students > 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该班级下还有学生，请先调整学生班级");
        }
        gsClassTeacherDao.deleteByQuery(QueryWrapper.create().where(GS_CLASS_TEACHER.CLASS_ID.eq(id)));
        boolean ok = gsClassDao.deleteById(id) > 0;
        if (ok) {
            auditService.record("gs", auth.currentUserId(), currentName(), "删除班级", "class", id, "");
        }
        return ok ? R.ok() : R.fail();
    }

    /** 保存班级任课老师(先清空再写入，仅允许老师角色) */
    private void saveClassTeachers(GsClass clazz) {
        gsClassTeacherDao.deleteByQuery(QueryWrapper.create().where(GS_CLASS_TEACHER.CLASS_ID.eq(clazz.getId())));
        if (clazz.getTeacherIds() == null) {
            return;
        }
        for (Long teacherId : clazz.getTeacherIds()) {
            if (teacherId == null) {
                continue;
            }
            GsUser teacher = gsUserDao.selectOneById(teacherId);
            if (teacher == null || !"teacher".equals(teacher.getRole())) {
                continue;
            }
            GsClassTeacher rel = new GsClassTeacher();
            rel.setClassId(clazz.getId());
            rel.setTeacherId(teacherId);
            rel.setSys001(LocalDateTime.now());
            rel.setSys005(1);
            gsClassTeacherDao.insert(rel);
        }
    }

    private String currentName() {
        GsUser user = auth.currentUser();
        return user == null ? "系统管理员" : user.getRealName();
    }

    private void fillClasses(List<GsClass> classes) {
        if (classes == null || classes.isEmpty()) {
            return;
        }
        List<Long> classIds = classes.stream().map(GsClass::getId).collect(Collectors.toList());
        List<GsClassTeacher> relations = gsClassTeacherDao.selectListByQuery(QueryWrapper.create()
                .where(GS_CLASS_TEACHER.CLASS_ID.in(classIds)));
        Map<Long, List<Long>> teacherIdMap = relations.stream().collect(Collectors.groupingBy(
                GsClassTeacher::getClassId, Collectors.mapping(GsClassTeacher::getTeacherId, Collectors.toList())));

        List<Long> teacherIds = classes.stream().map(GsClass::getHeadTeacherId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        relations.forEach(r -> {
            if (r.getTeacherId() != null && !teacherIds.contains(r.getTeacherId())) {
                teacherIds.add(r.getTeacherId());
            }
        });
        Map<Long, String> nameMap = teacherIds.isEmpty() ? Map.of()
                : gsUserDao.selectListByIds(teacherIds).stream()
                .collect(Collectors.toMap(GsUser::getId, GsUser::getRealName, (a, b) -> a));
        classes.forEach(c -> {
            c.setHeadTeacherName(nameMap.get(c.getHeadTeacherId()));
            List<Long> relIds = teacherIdMap.getOrDefault(c.getId(), List.of());
            c.setTeacherIds(relIds);
            c.setTeacherNames(relIds.stream().map(id -> nameMap.getOrDefault(id, ""))
                    .filter(name -> !name.isEmpty()).collect(Collectors.joining("、")));
            c.setStudentCount(gsUserDao.selectCountByQuery(
                    QueryWrapper.create().where(GS_USER.CLASS_ID.eq(c.getId()))));
        });
    }

    // ==================== 科目 ====================

    @GetMapping("/subject/page")
    public R<PageResult<GsSubject>> subjectPage(PageQuery pageQuery,
                                                @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(GS_SUBJECT.NAME.like(keyword).or(GS_SUBJECT.CODE.like(keyword)));
        }
        wrapper.orderBy(GS_SUBJECT.SORT, true).orderBy(GS_SUBJECT.ID, true);
        Page<GsSubject> page = gsSubjectDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/subject/list")
    public R<List<GsSubject>> subjectList() {
        auth.requireLogin();
        return R.ok(gsSubjectDao.selectListByQuery(QueryWrapper.create()
                .where(GS_SUBJECT.STATUS.eq(1)).orderBy(GS_SUBJECT.SORT, true)));
    }

    @PostMapping("/subject")
    public R<Void> saveSubject(@RequestBody GsSubject subject) {
        auth.requireAdmin();
        if (subject.getName() == null || subject.getName().trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "科目名称不能为空");
        }
        Long count = gsSubjectDao.selectCountByQuery(QueryWrapper.create()
                .where(GS_SUBJECT.NAME.eq(subject.getName().trim())));
        if (count != null && count > 0) {
            return R.fail(GlobalErrorCode.DATA_DUPLICATE.getCode(), "科目已存在");
        }
        subject.setId(null);
        subject.setName(subject.getName().trim());
        subject.setSys001(LocalDateTime.now());
        subject.setSys005(1);
        if (subject.getStatus() == null) {
            subject.setStatus(1);
        }
        return gsSubjectDao.insert(subject) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/subject/edit")
    public R<Void> editSubject(@RequestBody GsSubject subject) {
        auth.requireAdmin();
        if (subject.getId() == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST);
        }
        return gsSubjectDao.update(subject) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/subject/remove/{id}")
    public R<Void> removeSubject(@PathVariable Long id) {
        auth.requireAdmin();
        Long used = gsScoreDao.selectCountByQuery(QueryWrapper.create().where(GS_SCORE.SUBJECT_ID.eq(id)));
        if (used != null && used > 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该科目已有成绩记录，不能删除");
        }
        return gsSubjectDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 老师/学生账号 ====================

    @GetMapping("/user/page")
    public R<PageResult<GsUser>> userPage(PageQuery pageQuery,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String role,
                                          @RequestParam(required = false) Long classId) {
        auth.requireAdmin();
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(GS_USER.USERNAME.like(keyword).or(GS_USER.REAL_NAME.like(keyword)));
        }
        if (role != null && !role.isEmpty()) {
            wrapper.and(GS_USER.ROLE.eq(role));
        }
        if (classId != null) {
            wrapper.and(GS_USER.CLASS_ID.eq(classId));
        }
        wrapper.orderBy(GS_USER.ID, false);
        Page<GsUser> page = gsUserDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillUsers(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/user/list")
    public R<List<GsUser>> userList(@RequestParam(required = false) String role,
                                    @RequestParam(required = false) Long classId) {
        auth.requireRole("teacher");
        boolean admin = auth.isAdmin();
        QueryWrapper wrapper = QueryWrapper.create().where(GS_USER.STATUS.eq(1));
        if (role != null && !role.isEmpty()) {
            wrapper.and(GS_USER.ROLE.eq(role));
        }
        if (classId != null) {
            wrapper.and(GS_USER.CLASS_ID.eq(classId));
        }
        wrapper.orderBy(GS_USER.ID, true);
        List<GsUser> list = gsUserDao.selectListByQuery(wrapper);
        fillUsers(list);
        if (!admin) {
            list.forEach(u -> u.setPhone(null));
        }
        return R.ok(list);
    }

    @PostMapping("/user")
    public R<Void> saveUser(@RequestBody GsUser user) {
        auth.requireAdmin();
        if (user.getUsername() == null || user.getUsername().trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "用户名不能为空");
        }
        Long count = gsUserDao.selectCountByQuery(QueryWrapper.create()
                .where(GS_USER.USERNAME.eq(user.getUsername().trim())));
        if (count != null && count > 0) {
            return R.fail(GlobalErrorCode.DATA_DUPLICATE.getCode(), "用户名已存在");
        }
        if (user.getPassword() == null || user.getPassword().length() < 6) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "密码至少6位");
        }
        user.setId(null);
        user.setUsername(user.getUsername().trim());
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        user.setSys001(LocalDateTime.now());
        user.setSys005(1);
        if (user.getRole() == null || user.getRole().isEmpty()) {
            user.setRole("student");
        }
        if (user.getStatus() == null) {
            user.setStatus(1);
        }
        return gsUserDao.insert(user) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/user/edit")
    public R<Void> editUser(@RequestBody GsUser user) {
        auth.requireAdmin();
        if (user.getId() == null || gsUserDao.selectOneById(user.getId()) == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        // 编辑不修改密码与用户名
        user.setPassword(null);
        user.setUsername(null);
        return gsUserDao.update(user) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/user/reset-pwd/{id}")
    public R<Void> resetPwd(@PathVariable Long id, @RequestBody Map<String, String> body) {
        auth.requireAdmin();
        String password = body.get("password");
        if (password == null || password.length() < 6) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "密码至少6位");
        }
        GsUser user = new GsUser();
        user.setId(id);
        user.setPassword(passwordEncoder.encode(password));
        return gsUserDao.update(user) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/user/remove/{id}")
    public R<Void> removeUser(@PathVariable Long id) {
        auth.requireAdmin();
        GsUser user = gsUserDao.selectOneById(id);
        gsClassTeacherDao.deleteByQuery(QueryWrapper.create().where(GS_CLASS_TEACHER.TEACHER_ID.eq(id)));
        boolean ok = gsUserDao.deleteById(id) > 0;
        if (ok) {
            auditService.record("gs", auth.currentUserId(), currentName(), "删除账号", "user", id,
                    user == null ? "" : user.getUsername());
        }
        return ok ? R.ok() : R.fail();
    }

    private void fillUsers(List<GsUser> users) {
        if (users == null || users.isEmpty()) {
            return;
        }
        List<Long> classIds = users.stream().map(GsUser::getClassId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (!classIds.isEmpty()) {
            Map<Long, String> nameMap = gsClassDao.selectListByIds(classIds).stream()
                    .collect(Collectors.toMap(GsClass::getId, GsClass::getName, (a, b) -> a));
            users.forEach(u -> u.setClassName(nameMap.get(u.getClassId())));
        }
        users.forEach(u -> u.setPassword(null));
    }
}
