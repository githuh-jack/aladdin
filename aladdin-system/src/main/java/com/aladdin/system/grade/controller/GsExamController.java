package com.aladdin.system.grade.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.edu.service.EduMessageService;
import com.aladdin.system.grade.dao.GsClassDao;
import com.aladdin.system.grade.dao.GsExamDao;
import com.aladdin.system.grade.dao.GsScoreDao;
import com.aladdin.system.grade.entity.GsClass;
import com.aladdin.system.grade.entity.GsExam;
import com.aladdin.system.grade.entity.GsScore;
import com.aladdin.system.grade.entity.GsUser;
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

import static com.aladdin.system.grade.entity.table.GsExamTableDef.GS_EXAM;
import static com.aladdin.system.grade.entity.table.GsScoreTableDef.GS_SCORE;

/**
 * 成绩系统-考试管理(含成绩发布)
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/gs/exam")
public class GsExamController {

    private final GsExamDao gsExamDao;
    private final GsScoreDao gsScoreDao;
    private final GsClassDao gsClassDao;
    private final GsAuthHelper auth;
    private final EduMessageService messageService;
    private final EduAuditService auditService;

    public GsExamController(GsExamDao gsExamDao, GsScoreDao gsScoreDao, GsClassDao gsClassDao,
                            GsAuthHelper auth, EduMessageService messageService,
                            EduAuditService auditService) {
        this.gsExamDao = gsExamDao;
        this.gsScoreDao = gsScoreDao;
        this.gsClassDao = gsClassDao;
        this.auth = auth;
        this.messageService = messageService;
        this.auditService = auditService;
    }

    @GetMapping("/page")
    public R<PageResult<GsExam>> page(PageQuery pageQuery,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) Long classId,
                                      @RequestParam(required = false) Integer status) {
        auth.requireRole("teacher", "student");
        GsUser user = auth.currentUser();
        QueryWrapper wrapper = QueryWrapper.create();
        // 学生只看本班已发布考试(转班后仍可见已产生成绩的历史考试)
        if (user != null && "student".equals(user.getRole())) {
            List<Long> scored = scoredExamIds(user.getId());
            if (user.getClassId() == null && scored.isEmpty()) {
                return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
            }
            com.mybatisflex.core.query.QueryCondition scope =
                    new com.mybatisflex.core.query.QueryColumn("class_id").eq(user.getClassId());
            if (!scored.isEmpty()) {
                scope = scope.or(new com.mybatisflex.core.query.QueryColumn("id").in(scored));
            }
            wrapper.where(GS_EXAM.STATUS.eq(1)).and(scope);
        } else if (classId != null) {
            auth.requireClassAccess(classId);
            wrapper.where(GS_EXAM.CLASS_ID.eq(classId));
        } else {
            List<Long> scope = auth.accessibleClassIds();
            if (scope != null) {
                if (scope.isEmpty()) {
                    return R.ok(new PageResult<>(pageQuery.getPage(), pageQuery.getLimit(), 0L, List.of()));
                }
                wrapper.where(GS_EXAM.CLASS_ID.in(scope));
            }
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(GS_EXAM.NAME.like(keyword));
        }
        if (status != null && !(user != null && "student".equals(user.getRole()))) {
            wrapper.and(GS_EXAM.STATUS.eq(status));
        }
        wrapper.orderBy(GS_EXAM.ID, false);
        Page<GsExam> page = gsExamDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillExams(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/list")
    public R<List<GsExam>> list(@RequestParam(required = false) Integer status) {
        auth.requireRole("teacher", "student");
        QueryWrapper wrapper = QueryWrapper.create();
        GsUser user = auth.currentUser();
        if (user != null && "student".equals(user.getRole())) {
            List<Long> scored = scoredExamIds(user.getId());
            com.mybatisflex.core.query.QueryCondition scope =
                    new com.mybatisflex.core.query.QueryColumn("class_id").eq(user.getClassId());
            if (!scored.isEmpty()) {
                scope = scope.or(new com.mybatisflex.core.query.QueryColumn("id").in(scored));
            }
            wrapper.where(GS_EXAM.STATUS.eq(1)).and(scope);
        } else {
            if (status != null) {
                wrapper.where(GS_EXAM.STATUS.eq(status));
            }
            List<Long> scope = auth.accessibleClassIds();
            if (scope != null) {
                if (scope.isEmpty()) {
                    return R.ok(List.of());
                }
                wrapper.where(GS_EXAM.CLASS_ID.in(scope));
            }
        }
        wrapper.orderBy(GS_EXAM.ID, false);
        List<GsExam> list = gsExamDao.selectListByQuery(wrapper);
        fillExams(list);
        return R.ok(list);
    }

    @PostMapping
    public R<Void> save(@RequestBody GsExam exam) {
        auth.requireRole("teacher");
        if (exam.getName() == null || exam.getName().trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "考试名称不能为空");
        }
        if (exam.getClassId() == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择考试班级");
        }
        auth.requireClassAccess(exam.getClassId());
        exam.setId(null);
        exam.setName(exam.getName().trim());
        exam.setStatus(0);
        exam.setSys001(LocalDateTime.now());
        exam.setSys005(1);
        if (gsExamDao.insert(exam) <= 0) {
            return R.fail();
        }
        auditService.record("gs", auth.currentUserId(), currentName(), "新增考试", "exam", exam.getId(), exam.getName());
        return R.ok();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody GsExam exam) {
        auth.requireRole("teacher");
        GsExam db = gsExamDao.selectOneById(exam.getId());
        if (db == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(db.getClassId());
        if (db.getStatus() != null && db.getStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "已发布考试不能修改，请先撤回发布");
        }
        if (exam.getClassId() != null) {
            auth.requireClassAccess(exam.getClassId());
        }
        exam.setStatus(null);
        exam.setPublisherId(null);
        exam.setPublishTime(null);
        if (gsExamDao.update(exam) <= 0) {
            return R.fail();
        }
        auditService.record("gs", auth.currentUserId(), currentName(), "编辑考试", "exam", exam.getId(), exam.getName());
        return R.ok();
    }

    @PostMapping("/publish/{id}")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> publish(@PathVariable Long id) {
        auth.requireRole("teacher");
        GsExam exam = gsExamDao.selectOneById(id);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(exam.getClassId());
        Long count = gsScoreDao.selectCountByQuery(QueryWrapper.create().where(GS_SCORE.EXAM_ID.eq(id)));
        if (count == null || count == 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "请先录入成绩再发布");
        }
        exam.setStatus(1);
        exam.setPublisherId(auth.currentUserId());
        exam.setPublishTime(LocalDateTime.now());
        gsExamDao.update(exam);
        String senderName = auth.currentUser() == null ? "系统管理员" : auth.currentUser().getRealName();
        messageService.push("gs", auth.currentUserId(), senderName, "notice",
                "成绩发布：" + exam.getName(), "本次考试成绩已发布，可在成绩查询中查看。",
                "exam", id, 0L, "student", exam.getClassId());
        auditService.record("gs", auth.currentUserId(), senderName, "发布成绩", "exam", id, exam.getName());
        return R.ok();
    }

    @PostMapping("/unpublish/{id}")
    public R<Void> unpublish(@PathVariable Long id) {
        auth.requireRole("teacher");
        GsExam exam = gsExamDao.selectOneById(id);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(exam.getClassId());
        exam.setStatus(0);
        exam.setPublishTime(null);
        boolean ok = gsExamDao.update(exam) > 0;
        if (ok) {
            auditService.record("gs", auth.currentUserId(), currentName(), "撤回发布", "exam", id, exam.getName());
        }
        return ok ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> remove(@PathVariable Long id) {
        auth.requireRole("teacher");
        GsExam exam = gsExamDao.selectOneById(id);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        if (exam.getStatus() != null && exam.getStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "已发布考试不能删除，请先撤回发布");
        }
        auth.requireClassAccess(exam.getClassId());
        gsScoreDao.deleteByQuery(QueryWrapper.create().where(GS_SCORE.EXAM_ID.eq(id)));
        boolean ok = gsExamDao.deleteById(id) > 0;
        if (ok) {
            auditService.record("gs", auth.currentUserId(), currentName(), "删除考试", "exam", id, exam.getName());
        }
        return ok ? R.ok() : R.fail();
    }

    /** 考试详情(学生仅可见已发布) */
    @GetMapping("/detail/{id}")
    public R<GsExam> detail(@PathVariable Long id) {
        auth.requireRole("teacher", "student");
        GsExam exam = gsExamDao.selectOneById(id);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        GsUser user = auth.currentUser();
        if (user != null && "student".equals(user.getRole())) {
            if (exam.getStatus() == null || exam.getStatus() != 1) {
                return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "该考试成绩尚未发布");
            }
            boolean sameClass = exam.getClassId() != null && exam.getClassId().equals(user.getClassId());
            Long hasScore = gsScoreDao.selectCountByQuery(QueryWrapper.create()
                    .where(GS_SCORE.EXAM_ID.eq(id)).and(GS_SCORE.STUDENT_ID.eq(user.getId())));
            if (!sameClass && (hasScore == null || hasScore == 0)) {
                return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "无权查看该考试");
            }
        } else {
            auth.requireClassAccess(exam.getClassId());
        }
        fillExams(List.of(exam));
        return R.ok(exam);
    }

    private String currentName() {
        GsUser user = auth.currentUser();
        return user == null ? "系统管理员" : user.getRealName();
    }

    /** 学生已产生成绩的考试id(转班后用于回溯历史成绩) */
    private List<Long> scoredExamIds(Long studentId) {
        List<GsScore> scores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                .select(new com.mybatisflex.core.query.QueryColumn("exam_id"))
                .where(GS_SCORE.STUDENT_ID.eq(studentId)));
        return scores.stream().map(GsScore::getExamId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
    }

    private void fillExams(List<GsExam> exams) {
        if (exams == null || exams.isEmpty()) {
            return;
        }
        List<Long> classIds = exams.stream().map(GsExam::getClassId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> classMap = classIds.isEmpty() ? Map.of()
                : gsClassDao.selectListByIds(classIds).stream()
                .collect(Collectors.toMap(GsClass::getId, GsClass::getName, (a, b) -> a));
        exams.forEach(e -> {
            e.setClassName(classMap.get(e.getClassId()));
            e.setScoreCount(gsScoreDao.selectCountByQuery(
                    QueryWrapper.create().where(GS_SCORE.EXAM_ID.eq(e.getId()))));
        });
    }
}
