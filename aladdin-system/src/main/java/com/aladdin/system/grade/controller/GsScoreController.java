package com.aladdin.system.grade.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.grade.dao.GsExamDao;
import com.aladdin.system.grade.dao.GsScoreDao;
import com.aladdin.system.grade.dao.GsSubjectDao;
import com.aladdin.system.grade.dao.GsUserDao;
import com.aladdin.system.grade.entity.GsExam;
import com.aladdin.system.grade.entity.GsScore;
import com.aladdin.system.grade.entity.GsSubject;
import com.aladdin.system.grade.entity.GsUser;
import com.mybatisflex.core.query.QueryCondition;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.aladdin.system.grade.entity.table.GsScoreTableDef.GS_SCORE;
import static com.aladdin.system.grade.entity.table.GsUserTableDef.GS_USER;

/**
 * 成绩系统-成绩录入与展示
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/gs/score")
public class GsScoreController {

    private final GsScoreDao gsScoreDao;
    private final GsExamDao gsExamDao;
    private final GsSubjectDao gsSubjectDao;
    private final GsUserDao gsUserDao;
    private final GsAuthHelper auth;
    private final EduAuditService auditService;

    public GsScoreController(GsScoreDao gsScoreDao, GsExamDao gsExamDao, GsSubjectDao gsSubjectDao,
                             GsUserDao gsUserDao, GsAuthHelper auth, EduAuditService auditService) {
        this.gsScoreDao = gsScoreDao;
        this.gsExamDao = gsExamDao;
        this.gsSubjectDao = gsSubjectDao;
        this.gsUserDao = gsUserDao;
        this.auth = auth;
        this.auditService = auditService;
    }

    /** 录入页数据：班级学生名单 + 已有分数 */
    @GetMapping("/sheet")
    public R<Map<String, Object>> sheet(@RequestParam Long examId, @RequestParam Long subjectId) {
        auth.requireRole("teacher");
        GsExam exam = gsExamDao.selectOneById(examId);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "考试不存在");
        }
        auth.requireClassAccess(exam.getClassId());
        GsSubject subject = gsSubjectDao.selectOneById(subjectId);
        if (subject == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "科目不存在");
        }
        List<GsUser> students = gsUserDao.selectListByQuery(QueryWrapper.create()
                .where(GS_USER.CLASS_ID.eq(exam.getClassId()))
                .and(GS_USER.ROLE.eq("student"))
                .and(GS_USER.STATUS.eq(1))
                .orderBy(GS_USER.REAL_NAME, true));
        Map<Long, GsScore> scoreMap = gsScoreDao.selectListByQuery(QueryWrapper.create()
                        .where(GS_SCORE.EXAM_ID.eq(examId))
                        .and(GS_SCORE.SUBJECT_ID.eq(subjectId)))
                .stream().collect(Collectors.toMap(GsScore::getStudentId, s -> s, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (GsUser student : students) {
            GsScore score = scoreMap.get(student.getId());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("studentId", student.getId());
            row.put("studentName", student.getRealName());
            row.put("score", score == null ? null : score.getScore());
            row.put("scoreStatus", score == null || score.getScoreStatus() == null ? 0 : score.getScoreStatus());
            row.put("remark", score == null ? "" : score.getRemark());
            rows.add(row);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("exam", exam);
        data.put("subject", subject);
        data.put("published", exam.getStatus() != null && exam.getStatus() == 1);
        data.put("students", rows);
        return R.ok(data);
    }

    /** 批量录入/修改成绩(仅草稿考试可改) */
    @PostMapping("/save")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> save(@RequestBody ScoreBatch batch) {
        auth.requireRole("teacher");
        if (batch.getExamId() == null || batch.getSubjectId() == null) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择考试与科目");
        }
        GsExam exam = gsExamDao.selectOneById(batch.getExamId());
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "考试不存在");
        }
        auth.requireClassAccess(exam.getClassId());
        if (exam.getStatus() != null && exam.getStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "成绩已发布，请先撤回发布再修改");
        }
        GsSubject subject = gsSubjectDao.selectOneById(batch.getSubjectId());
        if (subject == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "科目不存在");
        }
        if (batch.getItems() == null || batch.getItems().isEmpty()) {
            return R.ok();
        }
        BigDecimal fullScore = subject.getFullScore() == null ? new BigDecimal("100") : subject.getFullScore();
        for (ScoreItem item : batch.getItems()) {
            if (item.getStudentId() == null) {
                return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "学生不能为空");
            }
            GsUser student = gsUserDao.selectOneById(item.getStudentId());
            if (student == null || !Objects.equals(student.getClassId(), exam.getClassId())) {
                return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "学生不属于该考试班级");
            }
            int status = item.getScoreStatus() == null ? 0 : item.getScoreStatus();
            if (status < 0 || status > 3) {
                return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "成绩状态不合法");
            }
            BigDecimal scoreValue = status == 0 ? item.getScore() : null;
            if (scoreValue != null) {
                if (scoreValue.compareTo(BigDecimal.ZERO) < 0
                        || scoreValue.compareTo(fullScore) > 0) {
                    return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(),
                            student.getRealName() + " 的分数需在0~" + fullScore.stripTrailingZeros().toPlainString() + "之间");
                }
            }
            GsScore exists = gsScoreDao.selectOneByQuery(QueryWrapper.create()
                    .where(GS_SCORE.EXAM_ID.eq(batch.getExamId()))
                    .and(GS_SCORE.SUBJECT_ID.eq(batch.getSubjectId()))
                    .and(GS_SCORE.STUDENT_ID.eq(item.getStudentId())));
            if (exists == null) {
                GsScore score = new GsScore();
                score.setExamId(batch.getExamId());
                score.setSubjectId(batch.getSubjectId());
                score.setStudentId(item.getStudentId());
                score.setClassId(exam.getClassId());
                score.setScore(scoreValue);
                score.setScoreStatus(status);
                score.setRemark(item.getRemark() == null ? "" : item.getRemark());
                score.setSys001(LocalDateTime.now());
                score.setSys005(1);
                gsScoreDao.insert(score);
            } else {
                exists.setScore(scoreValue);
                exists.setScoreStatus(status);
                exists.setRemark(item.getRemark() == null ? "" : item.getRemark());
                gsScoreDao.update(exists);
            }
        }
        auditService.record("gs", auth.currentUserId(), currentName(), "保存成绩", "exam",
                batch.getExamId(), "科目:" + subject.getName() + " 条数:" + batch.getItems().size());
        return R.ok();
    }

    /** 学生成绩单：仅本班已发布考试 */
    @GetMapping("/my")
    public R<List<Map<String, Object>>> my(@RequestParam(required = false) Long examId) {
        auth.requireRole("student", "teacher");
        GsUser user = auth.currentUser();
        if (user == null || !"student".equals(user.getRole())) {
            return R.ok(List.of());
        }
        if (user.getClassId() == null) {
            return R.ok(List.of());
        }
        QueryCondition scope = new com.mybatisflex.core.query.QueryColumn("class_id").eq(user.getClassId());
        List<Long> scoredExamIds = scoredExamIds(user.getId());
        if (!scoredExamIds.isEmpty()) {
            // 转班/升级后仍可见原班级已产生成绩的考试
            scope = scope.or(new com.mybatisflex.core.query.QueryColumn("id").in(scoredExamIds));
        }
        QueryWrapper examWrapper = QueryWrapper.create()
                .where(new com.mybatisflex.core.query.QueryColumn("status").eq(1))
                .and(scope);
        if (examId != null) {
            examWrapper.and(new com.mybatisflex.core.query.QueryColumn("id").eq(examId));
        }
        examWrapper.orderBy(new com.mybatisflex.core.query.QueryColumn("id"), false);
        List<GsExam> exams = gsExamDao.selectListByQuery(examWrapper);
        return R.ok(buildStudentSheets(exams, user.getId()));
    }

    /** 考试整体成绩(老师/管理员；学生仅返回本人) */
    @GetMapping("/exam/{examId}")
    public R<Map<String, Object>> examScores(@PathVariable Long examId) {
        auth.requireRole("teacher", "student");
        GsExam exam = gsExamDao.selectOneById(examId);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        GsUser user = auth.currentUser();
        boolean isStudent = user != null && "student".equals(user.getRole());
        if (isStudent) {
            if (exam.getStatus() == null || exam.getStatus() != 1) {
                return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "该考试成绩尚未发布");
            }
            Map<String, Object> data = new HashMap<>();
            data.put("exam", exam);
            data.put("mine", buildStudentSheets(List.of(exam), user.getId()));
            return R.ok(data);
        }
        auth.requireClassAccess(exam.getClassId());
        List<GsScore> scores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                .where(GS_SCORE.EXAM_ID.eq(examId)));
        List<Long> activeIds = activeStudentIds(exam.getClassId());
        scores = scores.stream().filter(s -> activeIds.contains(s.getStudentId())).collect(Collectors.toList());
        fillScoreNames(scores);
        Map<Long, List<GsScore>> bySubject = scores.stream()
                .collect(Collectors.groupingBy(GsScore::getSubjectId, LinkedHashMap::new, Collectors.toList()));
        bySubject.values().forEach(this::assignRank);
        Map<String, Object> data = new HashMap<>();
        data.put("exam", exam);
        data.put("scores", scores);
        return R.ok(data);
    }

    /** 单科排名 */
    @GetMapping("/rank")
    public R<List<GsScore>> rank(@RequestParam Long examId, @RequestParam Long subjectId) {
        auth.requireRole("teacher", "student");
        GsExam exam = gsExamDao.selectOneById(examId);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        GsUser user = auth.currentUser();
        if (user != null && "student".equals(user.getRole())
                && (exam.getStatus() == null || exam.getStatus() != 1)) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "该考试成绩尚未发布");
        }
        if (user == null || !"student".equals(user.getRole())) {
            auth.requireClassAccess(exam.getClassId());
        }
        List<GsScore> scores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                .where(GS_SCORE.EXAM_ID.eq(examId))
                .and(GS_SCORE.SUBJECT_ID.eq(subjectId)));
        List<Long> activeIds = activeStudentIds(exam.getClassId());
        scores = scores.stream().filter(s -> activeIds.contains(s.getStudentId())).collect(Collectors.toList());
        fillScoreNames(scores);
        assignRank(scores);
        return R.ok(scores);
    }

    /** 班级成绩分析：科目统计 + 总分排名 */
    @GetMapping("/analysis")
    public R<Map<String, Object>> analysis(@RequestParam Long examId) {
        auth.requireRole("teacher");
        GsExam exam = gsExamDao.selectOneById(examId);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(exam.getClassId());
        List<Long> activeIds = activeStudentIds(exam.getClassId());
        List<GsScore> scores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                        .where(GS_SCORE.EXAM_ID.eq(examId))).stream()
                .filter(s -> activeIds.contains(s.getStudentId())).collect(Collectors.toList());
        fillScoreNames(scores);

        Map<Long, GsSubject> subjectMap = gsSubjectDao.selectListByQuery(QueryWrapper.create()).stream()
                .collect(Collectors.toMap(GsSubject::getId, s -> s, (a, b) -> a));
        Map<Long, List<GsScore>> bySubject = scores.stream()
                .collect(Collectors.groupingBy(GsScore::getSubjectId, LinkedHashMap::new, Collectors.toList()));

        List<Map<String, Object>> subjectStats = new ArrayList<>();
        for (Map.Entry<Long, List<GsScore>> entry : bySubject.entrySet()) {
            GsSubject subject = subjectMap.get(entry.getKey());
            BigDecimal full = subject == null || subject.getFullScore() == null
                    ? new BigDecimal("100") : subject.getFullScore();
            List<GsScore> list = entry.getValue();
            List<BigDecimal> values = list.stream().filter(s -> s.getScore() != null)
                    .map(GsScore::getScore).collect(Collectors.toList());
            BigDecimal sum = values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal avg = values.isEmpty() ? BigDecimal.ZERO
                    : sum.divide(BigDecimal.valueOf(values.size()), 1, RoundingMode.HALF_UP);
            BigDecimal max = values.stream().max(Comparator.naturalOrder()).orElse(null);
            BigDecimal min = values.stream().min(Comparator.naturalOrder()).orElse(null);
            BigDecimal passLine = full.multiply(new BigDecimal("0.6"));
            BigDecimal excellentLine = full.multiply(new BigDecimal("0.85"));
            long pass = values.stream().filter(v -> v.compareTo(passLine) >= 0).count();
            long excellent = values.stream().filter(v -> v.compareTo(excellentLine) >= 0).count();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("subjectId", entry.getKey());
            row.put("subjectName", subject == null ? "" : subject.getName());
            row.put("fullScore", full);
            row.put("enteredCount", values.size());
            row.put("absentCount", list.stream().filter(s -> Integer.valueOf(1).equals(s.getScoreStatus())).count());
            row.put("exemptCount", list.stream().filter(s -> Integer.valueOf(2).equals(s.getScoreStatus())).count());
            row.put("deferredCount", list.stream().filter(s -> Integer.valueOf(3).equals(s.getScoreStatus())).count());
            row.put("avgScore", avg);
            row.put("maxScore", max);
            row.put("minScore", min);
            row.put("passRate", values.isEmpty() ? 0 : BigDecimal.valueOf(pass * 100L)
                    .divide(BigDecimal.valueOf(values.size()), 1, RoundingMode.HALF_UP));
            row.put("excellentRate", values.isEmpty() ? 0 : BigDecimal.valueOf(excellent * 100L)
                    .divide(BigDecimal.valueOf(values.size()), 1, RoundingMode.HALF_UP));
            subjectStats.add(row);
        }

        Map<Long, BigDecimal> totalMap = new LinkedHashMap<>();
        for (GsScore score : scores) {
            if (score.getScore() != null) {
                totalMap.merge(score.getStudentId(), score.getScore(), BigDecimal::add);
            }
        }
        Map<Long, String> nameMap = activeIds.isEmpty() ? Map.of()
                : gsUserDao.selectListByIds(activeIds).stream()
                .collect(Collectors.toMap(GsUser::getId, GsUser::getRealName, (a, b) -> a));
        List<Map<String, Object>> totalRows = new ArrayList<>();
        totalMap.forEach((studentId, total) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("studentId", studentId);
            row.put("studentName", nameMap.getOrDefault(studentId, ""));
            row.put("totalScore", total);
            totalRows.add(row);
        });
        totalRows.sort(Comparator.comparing((Map<String, Object> r) -> (BigDecimal) r.get("totalScore")).reversed());
        BigDecimal prev = null;
        int rank = 0;
        for (int i = 0; i < totalRows.size(); i++) {
            BigDecimal current = (BigDecimal) totalRows.get(i).get("totalScore");
            if (prev == null || prev.compareTo(current) != 0) {
                rank = i + 1;
            }
            totalRows.get(i).put("rank", rank);
            prev = current;
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exam", exam);
        data.put("studentCount", activeIds.size());
        data.put("subjectStats", subjectStats);
        data.put("totalRank", totalRows);
        return R.ok(data);
    }

    /** 导出成绩 CSV(可直接用 Excel 打开) */
    @GetMapping("/export")
    public void export(@RequestParam Long examId, @RequestParam Long subjectId,
                       HttpServletResponse response) throws IOException {
        auth.requireRole("teacher");
        GsExam exam = gsExamDao.selectOneById(examId);
        if (exam == null) {
            throw new com.aladdin.common.core.exception.BusinessException(GlobalErrorCode.DATA_NOT_FOUND);
        }
        auth.requireClassAccess(exam.getClassId());
        GsSubject subject = gsSubjectDao.selectOneById(subjectId);
        List<GsScore> scores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                .where(GS_SCORE.EXAM_ID.eq(examId)).and(GS_SCORE.SUBJECT_ID.eq(subjectId)));
        Map<Long, GsScore> scoreMap = scores.stream()
                .collect(Collectors.toMap(GsScore::getStudentId, s -> s, (a, b) -> a));
        List<GsUser> students = gsUserDao.selectListByQuery(QueryWrapper.create()
                .where(GS_USER.CLASS_ID.eq(exam.getClassId()))
                .and(GS_USER.ROLE.eq("student"))
                .and(GS_USER.STATUS.eq(1))
                .orderBy(GS_USER.REAL_NAME, true));
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=score_" + examId + "_" + subjectId + ".csv");
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("姓名,分数,状态,备注");
        for (GsUser student : students) {
            GsScore score = scoreMap.get(student.getId());
            writer.println(csv(student.getRealName()) + "," +
                    (score == null || score.getScore() == null ? "" : score.getScore().toPlainString()) + "," +
                    statusText(score == null ? 0 : score.getScoreStatus()) + "," +
                    csv(score == null ? "" : score.getRemark()));
        }
        writer.flush();
    }

    /** 导入成绩 CSV：姓名,分数,状态,备注(状态支持 正常/缺考/免考/缓考) */
    @PostMapping("/import")
    @Transactional(rollbackFor = Exception.class)
    public R<Map<String, Object>> importCsv(@RequestParam Long examId, @RequestParam Long subjectId,
                                            @RequestParam("file") MultipartFile file) throws IOException {
        auth.requireRole("teacher");
        GsExam exam = gsExamDao.selectOneById(examId);
        if (exam == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "考试不存在");
        }
        auth.requireClassAccess(exam.getClassId());
        if (exam.getStatus() != null && exam.getStatus() == 1) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "成绩已发布，请先撤回发布再导入");
        }
        GsSubject subject = gsSubjectDao.selectOneById(subjectId);
        if (subject == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "科目不存在");
        }
        BigDecimal fullScore = subject.getFullScore() == null ? new BigDecimal("100") : subject.getFullScore();
        Map<String, GsUser> studentMap = gsUserDao.selectListByQuery(QueryWrapper.create()
                        .where(GS_USER.CLASS_ID.eq(exam.getClassId()))
                        .and(GS_USER.ROLE.eq("student"))
                        .and(GS_USER.STATUS.eq(1))).stream()
                .collect(Collectors.toMap(GsUser::getRealName, u -> u, (a, b) -> a));
        int updated = 0;
        int skipped = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean first = true;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty()) {
                    continue;
                }
                if (first) {
                    first = false;
                    if (line.contains("姓名")) {
                        continue;
                    }
                }
                String[] cells = line.split(",", -1);
                if (cells.length < 2) {
                    skipped++;
                    continue;
                }
                String name = cells[0].trim().replace("\"", "");
                GsUser student = studentMap.get(name);
                if (student == null) {
                    skipped++;
                    continue;
                }
                int status = parseStatus(cells.length > 2 ? cells[2].trim() : "");
                BigDecimal value = null;
                String scoreText = cells[1].trim();
                if (!scoreText.isEmpty()) {
                    try {
                        value = new BigDecimal(scoreText);
                    } catch (Exception e) {
                        skipped++;
                        continue;
                    }
                }
                if (status == 0 && value != null
                        && (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(fullScore) > 0)) {
                    skipped++;
                    continue;
                }
                if (status != 0) {
                    value = null;
                }
                String remark = cells.length > 3 ? cells[3].trim().replace("\"", "") : "";
                GsScore exists = gsScoreDao.selectOneByQuery(QueryWrapper.create()
                        .where(GS_SCORE.EXAM_ID.eq(examId))
                        .and(GS_SCORE.SUBJECT_ID.eq(subjectId))
                        .and(GS_SCORE.STUDENT_ID.eq(student.getId())));
                if (exists == null) {
                    GsScore score = new GsScore();
                    score.setExamId(examId);
                    score.setSubjectId(subjectId);
                    score.setStudentId(student.getId());
                    score.setClassId(exam.getClassId());
                    score.setScore(value);
                    score.setScoreStatus(status);
                    score.setRemark(remark);
                    score.setSys001(LocalDateTime.now());
                    score.setSys005(1);
                    gsScoreDao.insert(score);
                } else {
                    exists.setScore(value);
                    exists.setScoreStatus(status);
                    exists.setRemark(remark);
                    gsScoreDao.update(exists);
                }
                updated++;
            }
        }
        auditService.record("gs", auth.currentUserId(), currentName(), "导入成绩", "exam",
                examId, "科目:" + subject.getName() + " 成功:" + updated + " 跳过:" + skipped);
        Map<String, Object> data = new HashMap<>();
        data.put("updated", updated);
        data.put("skipped", skipped);
        return R.ok(data);
    }

    /** 学生已产生成绩的考试id(转班后用于回溯历史成绩) */
    private List<Long> scoredExamIds(Long studentId) {
        List<GsScore> scores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                .select(new com.mybatisflex.core.query.QueryColumn("exam_id"))
                .where(GS_SCORE.STUDENT_ID.eq(studentId)));
        return scores.stream().map(GsScore::getExamId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
    }

    private List<Map<String, Object>> buildStudentSheets(List<GsExam> exams, Long studentId) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (exams == null || exams.isEmpty()) {
            return result;
        }
        List<Long> examIds = exams.stream().map(GsExam::getId).collect(Collectors.toList());
        List<GsScore> scores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                .where(GS_SCORE.STUDENT_ID.eq(studentId))
                .and(GS_SCORE.EXAM_ID.in(examIds)));
        List<GsScore> allScores = gsScoreDao.selectListByQuery(QueryWrapper.create()
                .where(GS_SCORE.EXAM_ID.in(examIds)));
        Map<Long, List<GsScore>> allByExam = allScores.stream()
                .collect(Collectors.groupingBy(GsScore::getExamId));
        List<Long> subjectIds = scores.stream().map(GsScore::getSubjectId).distinct().collect(Collectors.toList());
        Map<Long, GsSubject> subjectMap = subjectIds.isEmpty() ? Map.of()
                : gsSubjectDao.selectListByIds(subjectIds).stream()
                .collect(Collectors.toMap(GsSubject::getId, s -> s, (a, b) -> a));
        Map<Long, List<GsScore>> byExam = scores.stream()
                .collect(Collectors.groupingBy(GsScore::getExamId));
        for (GsExam exam : exams) {
            List<GsScore> examScores = byExam.getOrDefault(exam.getId(), List.of());
            List<Map<String, Object>> subjects = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            BigDecimal totalFull = BigDecimal.ZERO;
            List<Long> activeIds = activeStudentIds(exam.getClassId());
            for (GsScore score : examScores) {
                GsSubject subject = subjectMap.get(score.getSubjectId());
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("subjectId", score.getSubjectId());
                row.put("subjectName", subject == null ? "" : subject.getName());
                row.put("fullScore", subject == null ? null : subject.getFullScore());
                row.put("score", score.getScore());
                row.put("scoreStatus", score.getScoreStatus() == null ? 0 : score.getScoreStatus());
                row.put("classRank", classRank(score, activeIds));
                subjects.add(row);
                if (score.getScore() != null) {
                    total = total.add(score.getScore());
                }
                if (subject != null && subject.getFullScore() != null) {
                    totalFull = totalFull.add(subject.getFullScore());
                }
            }
            Map<Long, BigDecimal> totals = new LinkedHashMap<>();
            for (GsScore score : allByExam.getOrDefault(exam.getId(), List.of())) {
                if (score.getScore() != null && activeIds.contains(score.getStudentId())) {
                    totals.merge(score.getStudentId(), score.getScore(), BigDecimal::add);
                }
            }
            int totalRank = 0;
            BigDecimal myTotal = total;
            if (totals.containsKey(studentId)) {
                totalRank = (int) totals.values().stream()
                        .filter(v -> v.compareTo(myTotal) > 0).count() + 1;
            }
            Map<String, Object> sheet = new LinkedHashMap<>();
            sheet.put("examId", exam.getId());
            sheet.put("examName", exam.getName());
            sheet.put("term", exam.getTerm());
            sheet.put("examDate", exam.getExamDate());
            sheet.put("subjects", subjects);
            sheet.put("totalScore", total);
            sheet.put("totalFullScore", totalFull);
            sheet.put("totalRank", totalRank);
            sheet.put("totalStudents", totals.size());
            result.add(sheet);
        }
        return result;
    }

    private List<Long> activeStudentIds(Long classId) {
        if (classId == null) {
            return List.of();
        }
        return gsUserDao.selectListByQuery(QueryWrapper.create()
                        .select(GS_USER.ID)
                        .where(GS_USER.CLASS_ID.eq(classId))
                        .and(GS_USER.ROLE.eq("student"))
                        .and(GS_USER.STATUS.eq(1)))
                .stream().map(GsUser::getId).collect(Collectors.toList());
    }

    private Integer classRank(GsScore score, List<Long> activeIds) {
        if (score.getScore() == null || score.getClassId() == null) {
            return null;
        }
        QueryWrapper wrapper = QueryWrapper.create()
                .where(GS_SCORE.EXAM_ID.eq(score.getExamId()))
                .and(GS_SCORE.SUBJECT_ID.eq(score.getSubjectId()))
                .and(GS_SCORE.CLASS_ID.eq(score.getClassId()))
                .and(GS_SCORE.SCORE.gt(score.getScore()));
        if (activeIds != null && !activeIds.isEmpty()) {
            wrapper.and(GS_SCORE.STUDENT_ID.in(activeIds));
        }
        Long higher = gsScoreDao.selectCountByQuery(wrapper);
        return higher == null ? 1 : higher.intValue() + 1;
    }

    /** 同分同名次 */
    private void assignRank(List<GsScore> scores) {
        scores.sort(Comparator.comparing((GsScore s) -> s.getScore() == null ? BigDecimal.valueOf(-1) : s.getScore()).reversed());
        int rank = 0;
        BigDecimal prev = null;
        for (int i = 0; i < scores.size(); i++) {
            BigDecimal current = scores.get(i).getScore();
            if (prev == null || current == null || prev.compareTo(current) != 0) {
                rank = i + 1;
            }
            scores.get(i).setClassRank(rank);
            prev = current;
        }
    }

    private void fillScoreNames(List<GsScore> scores) {
        if (scores == null || scores.isEmpty()) {
            return;
        }
        List<Long> studentIds = scores.stream().map(GsScore::getStudentId).distinct().collect(Collectors.toList());
        List<Long> subjectIds = scores.stream().map(GsScore::getSubjectId).distinct().collect(Collectors.toList());
        Map<Long, String> studentMap = studentIds.isEmpty() ? Map.of()
                : gsUserDao.selectListByIds(studentIds).stream()
                .collect(Collectors.toMap(GsUser::getId, GsUser::getRealName, (a, b) -> a));
        Map<Long, GsSubject> subjectMap = subjectIds.isEmpty() ? Map.of()
                : gsSubjectDao.selectListByIds(subjectIds).stream()
                .collect(Collectors.toMap(GsSubject::getId, s -> s, (a, b) -> a));
        scores.forEach(s -> {
            s.setStudentName(studentMap.get(s.getStudentId()));
            GsSubject subject = subjectMap.get(s.getSubjectId());
            s.setSubjectName(subject == null ? "" : subject.getName());
            s.setFullScore(subject == null ? null : subject.getFullScore());
        });
    }

    private String currentName() {
        GsUser user = auth.currentUser();
        return user == null ? "系统管理员" : user.getRealName();
    }

    private String statusText(Integer status) {
        if (status == null) {
            return "正常";
        }
        switch (status) {
            case 1:
                return "缺考";
            case 2:
                return "免考";
            case 3:
                return "缓考";
            default:
                return "正常";
        }
    }

    private int parseStatus(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        switch (text) {
            case "1":
            case "缺考":
                return 1;
            case "2":
            case "免考":
                return 2;
            case "3":
            case "缓考":
                return 3;
            default:
                return 0;
        }
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /** 批量录入请求 */
    public static class ScoreBatch {
        private Long examId;
        private Long subjectId;
        private List<ScoreItem> items;

        public Long getExamId() {
            return examId;
        }

        public void setExamId(Long examId) {
            this.examId = examId;
        }

        public Long getSubjectId() {
            return subjectId;
        }

        public void setSubjectId(Long subjectId) {
            this.subjectId = subjectId;
        }

        public List<ScoreItem> getItems() {
            return items;
        }

        public void setItems(List<ScoreItem> items) {
            this.items = items;
        }
    }

    public static class ScoreItem {
        private Long studentId;
        private BigDecimal score;
        private Integer scoreStatus;
        private String remark;

        public Long getStudentId() {
            return studentId;
        }

        public void setStudentId(Long studentId) {
            this.studentId = studentId;
        }

        public BigDecimal getScore() {
            return score;
        }

        public void setScore(BigDecimal score) {
            this.score = score;
        }

        public Integer getScoreStatus() {
            return scoreStatus;
        }

        public void setScoreStatus(Integer scoreStatus) {
            this.scoreStatus = scoreStatus;
        }

        public String getRemark() {
            return remark;
        }

        public void setRemark(String remark) {
            this.remark = remark;
        }
    }
}
