package com.aladdin.system.pm.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.pm.dao.PmBugDao;
import com.aladdin.system.pm.dao.PmCaseDao;
import com.aladdin.system.pm.dao.PmCommitDao;
import com.aladdin.system.pm.dao.PmFileDao;
import com.aladdin.system.pm.dao.PmModuleDao;
import com.aladdin.system.pm.dao.PmPlanDao;
import com.aladdin.system.pm.dao.PmProductDao;
import com.aladdin.system.pm.dao.PmProgramDao;
import com.aladdin.system.pm.dao.PmProjectDao;
import com.aladdin.system.pm.dao.PmProjectProductDao;
import com.aladdin.system.pm.dao.PmProjectStoryDao;
import com.aladdin.system.pm.dao.PmReleaseDao;
import com.aladdin.system.pm.dao.PmStoryDao;
import com.aladdin.system.pm.dao.PmTaskDao;
import com.aladdin.system.pm.dao.PmTeamDao;
import com.aladdin.system.pm.dao.PmUserDao;
import com.aladdin.system.pm.dao.PmWorklogDao;
import com.aladdin.system.pm.entity.PmBug;
import com.aladdin.system.pm.entity.PmCase;
import com.aladdin.system.pm.entity.PmFile;
import com.aladdin.system.pm.entity.PmModule;
import com.aladdin.system.pm.entity.PmPlan;
import com.aladdin.system.pm.entity.PmProduct;
import com.aladdin.system.pm.entity.PmProgram;
import com.aladdin.system.pm.entity.PmProject;
import com.aladdin.system.pm.entity.PmProjectProduct;
import com.aladdin.system.pm.entity.PmProjectStory;
import com.aladdin.system.pm.entity.PmRelease;
import com.aladdin.system.pm.entity.PmStory;
import com.aladdin.system.pm.entity.PmTask;
import com.aladdin.system.pm.entity.PmTeam;
import com.aladdin.system.pm.entity.PmUser;
import com.aladdin.system.pm.entity.PmWorklog;
import com.aladdin.system.pm.service.PmLifecycleService;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.aladdin.system.pm.entity.table.PmBugTableDef.PM_BUG;
import static com.aladdin.system.pm.entity.table.PmCaseTableDef.PM_CASE;
import static com.aladdin.system.pm.entity.table.PmFileTableDef.PM_FILE;
import static com.aladdin.system.pm.entity.table.PmModuleTableDef.PM_MODULE;
import static com.aladdin.system.pm.entity.table.PmPlanTableDef.PM_PLAN;
import static com.aladdin.system.pm.entity.table.PmProjectProductTableDef.PM_PROJECT_PRODUCT;
import static com.aladdin.system.pm.entity.table.PmProjectStoryTableDef.PM_PROJECT_STORY;
import static com.aladdin.system.pm.entity.table.PmStoryTableDef.PM_STORY;
import static com.aladdin.system.pm.entity.table.PmTaskTableDef.PM_TASK;
import static com.aladdin.system.pm.entity.table.PmTeamTableDef.PM_TEAM;
import static com.aladdin.system.pm.entity.table.PmWorklogTableDef.PM_WORKLOG;

/**
 * 项目管理系统-工作台/统计/工时/项目文件
 *
 * @author cles
 * @date 2026/11/04
 */
@PreAuthorize("@pmAuthHelper.canAccess()")
@RestController
@RequestMapping("/pm")
public class PmStatController {

    private final PmBugDao pmBugDao;
    private final PmTaskDao pmTaskDao;
    private final PmWorklogDao pmWorklogDao;
    private final PmLifecycleService lifecycleService;
    private final PmFileDao pmFileDao;
    private final PmUserDao pmUserDao;
    private final PmProjectDao pmProjectDao;
    private final PmStoryDao pmStoryDao;
    private final PmProgramDao pmProgramDao;
    private final PmProductDao pmProductDao;
    private final PmReleaseDao pmReleaseDao;
    private final PmCaseDao pmCaseDao;
    private final PmCommitDao pmCommitDao;
    private final PmModuleDao pmModuleDao;
    private final PmPlanDao pmPlanDao;
    private final PmProjectProductDao pmProjectProductDao;
    private final PmProjectStoryDao pmProjectStoryDao;
    private final PmTeamDao pmTeamDao;
    private final PmAuthHelper auth;

    public PmStatController(PmBugDao pmBugDao, PmTaskDao pmTaskDao, PmWorklogDao pmWorklogDao,
                            PmLifecycleService lifecycleService,
                            PmFileDao pmFileDao, PmUserDao pmUserDao, PmProjectDao pmProjectDao,
                            PmStoryDao pmStoryDao, PmProgramDao pmProgramDao, PmProductDao pmProductDao,
                            PmReleaseDao pmReleaseDao, PmCaseDao pmCaseDao, PmCommitDao pmCommitDao,
                            PmModuleDao pmModuleDao, PmPlanDao pmPlanDao,
                            PmProjectProductDao pmProjectProductDao, PmProjectStoryDao pmProjectStoryDao,
                            PmTeamDao pmTeamDao, PmAuthHelper auth) {
        this.pmBugDao = pmBugDao;
        this.pmTaskDao = pmTaskDao;
        this.pmWorklogDao = pmWorklogDao;
        this.lifecycleService = lifecycleService;
        this.pmFileDao = pmFileDao;
        this.pmUserDao = pmUserDao;
        this.pmProjectDao = pmProjectDao;
        this.pmStoryDao = pmStoryDao;
        this.pmProgramDao = pmProgramDao;
        this.pmProductDao = pmProductDao;
        this.pmReleaseDao = pmReleaseDao;
        this.pmCaseDao = pmCaseDao;
        this.pmCommitDao = pmCommitDao;
        this.pmModuleDao = pmModuleDao;
        this.pmPlanDao = pmPlanDao;
        this.pmProjectProductDao = pmProjectProductDao;
        this.pmProjectStoryDao = pmProjectStoryDao;
        this.pmTeamDao = pmTeamDao;
        this.auth = auth;
    }

    // ==================== 工作台 ====================

    /** 我的工作台：未完成任务 + 未完成Bug */
    @GetMapping("/workbench")
    public R<Map<String, Object>> workbench(@RequestParam(required = false) Long projectId) {
        Long me = auth.currentPmUserId();
        Map<String, Object> result = new LinkedHashMap<>();
        if (me == null) {
            result.put("tasks", List.of());
            result.put("bugs", List.of());
            return R.ok(result);
        }
        QueryWrapper taskWrapper = QueryWrapper.create()
                .where(PM_TASK.ASSIGNED_TO.eq(me))
                .and(PM_TASK.STATUS.in("wait", "doing"))
                .orderBy(PM_TASK.ID, false);
        if (projectId != null) {
            taskWrapper.and(PM_TASK.PROJECT_ID.eq(projectId));
        }
        List<PmTask> tasks = pmTaskDao.selectListByQuery(taskWrapper);
        QueryWrapper bugWrapper = QueryWrapper.create()
                .where(PM_BUG.ASSIGNED_TO.eq(me))
                .and(PM_BUG.STATUS.in("active", "resolved"))
                .orderBy(PM_BUG.ID, false);
        if (projectId != null) {
            bugWrapper.and(PM_BUG.PROJECT_ID.eq(projectId));
        }
        List<PmBug> bugs = pmBugDao.selectListByQuery(bugWrapper);
        fillTasks(tasks);
        fillBugs(bugs);
        result.put("tasks", tasks);
        result.put("bugs", bugs);
        return R.ok(result);
    }

    // ==================== 分析概览 ====================

    /** 首页分析：项目/需求/任务/缺陷/用例/工时等基础数据聚合 */
    @GetMapping("/stat/dashboard")
    public R<Map<String, Object>> dashboard() {
        List<PmProject> projects = pmProjectDao.selectListByQuery(QueryWrapper.create());
        List<PmStory> stories = pmStoryDao.selectListByQuery(QueryWrapper.create());
        List<PmTask> tasks = pmTaskDao.selectListByQuery(QueryWrapper.create());
        List<PmBug> bugs = pmBugDao.selectListByQuery(QueryWrapper.create());
        List<PmWorklog> logs = pmWorklogDao.selectListByQuery(QueryWrapper.create());
        List<PmRelease> releases = pmReleaseDao.selectListByQuery(QueryWrapper.create());
        List<PmCase> cases = pmCaseDao.selectListByQuery(QueryWrapper.create());
        List<PmUser> pmUsers = pmUserDao.selectListByQuery(QueryWrapper.create());
        Map<Long, String> userNames = new HashMap<>();
        for (PmUser user : pmUsers) {
            String name = user.getRealName();
            userNames.put(user.getId(),
                    name == null || name.isEmpty() ? user.getUsername() : name);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("programs", pmProgramDao.selectCountByQuery(QueryWrapper.create()));
        result.put("products", pmProductDao.selectCountByQuery(QueryWrapper.create()));
        result.put("projects", projects.size());
        result.put("users", pmUsers.size());
        result.put("files", pmFileDao.selectCountByQuery(QueryWrapper.create()));
        result.put("commits", pmCommitDao.selectCountByQuery(QueryWrapper.create()));

        Map<String, Object> releaseStat = new LinkedHashMap<>();
        releaseStat.put("total", releases.size());
        releaseStat.put("published", releases.stream().filter(r -> r.getStatus() != null && r.getStatus() == 1).count());
        result.put("releases", releaseStat);

        Map<String, Object> storyStat = new LinkedHashMap<>();
        storyStat.put("total", stories.size());
        storyStat.put("draft", stories.stream().filter(s -> "draft".equals(s.getStatus())).count());
        storyStat.put("active", stories.stream().filter(s -> "active".equals(s.getStatus())).count());
        storyStat.put("closed", stories.stream().filter(s -> "closed".equals(s.getStatus())).count());
        result.put("stories", storyStat);

        long taskDone = tasks.stream()
                .filter(t -> "done".equals(t.getStatus()) || "closed".equals(t.getStatus())).count();
        Map<String, Object> taskStat = new LinkedHashMap<>();
        taskStat.put("total", tasks.size());
        taskStat.put("wait", tasks.stream().filter(t -> "wait".equals(t.getStatus())).count());
        taskStat.put("doing", tasks.stream().filter(t -> "doing".equals(t.getStatus())).count());
        taskStat.put("done", tasks.stream().filter(t -> "done".equals(t.getStatus())).count());
        taskStat.put("closed", tasks.stream().filter(t -> "closed".equals(t.getStatus())).count());
        taskStat.put("doneRate", tasks.isEmpty() ? 0 : Math.round(taskDone * 1000.0 / tasks.size()) / 10.0);
        result.put("tasks", taskStat);

        Map<String, Object> bugStat = new LinkedHashMap<>();
        bugStat.put("total", bugs.size());
        bugStat.put("active", bugs.stream().filter(b -> "active".equals(b.getStatus())).count());
        bugStat.put("resolved", bugs.stream().filter(b -> "resolved".equals(b.getStatus())).count());
        bugStat.put("closed", bugs.stream().filter(b -> "closed".equals(b.getStatus())).count());
        List<Map<String, Object>> severities = new ArrayList<>();
        for (int severity = 1; severity <= 4; severity++) {
            final int target = severity;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("severity", severity);
            item.put("count", bugs.stream()
                    .filter(b -> b.getSeverity() != null && b.getSeverity() == target).count());
            severities.add(item);
        }
        bugStat.put("severities", severities);
        result.put("bugs", bugStat);

        Map<String, Object> caseStat = new LinkedHashMap<>();
        caseStat.put("total", cases.size());
        caseStat.put("pass", cases.stream().filter(c -> "pass".equals(c.getLastResult())).count());
        caseStat.put("fail", cases.stream().filter(c -> "fail".equals(c.getLastResult())).count());
        caseStat.put("blocked", cases.stream().filter(c -> "blocked".equals(c.getLastResult())).count());
        caseStat.put("none", cases.stream().filter(c -> c.getLastResult() == null || c.getLastResult().isEmpty()).count());
        result.put("cases", caseStat);

        BigDecimal totalHours = logs.stream().map(PmWorklog::getHours).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        YearMonth currentMonth = YearMonth.now();
        BigDecimal monthHours = logs.stream()
                .filter(l -> l.getWorkDate() != null && YearMonth.from(l.getWorkDate()).equals(currentMonth))
                .map(PmWorklog::getHours).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<String, Object> worklogStat = new LinkedHashMap<>();
        worklogStat.put("totalHours", totalHours);
        worklogStat.put("monthHours", monthHours);
        result.put("worklog", worklogStat);

        LocalDate start = LocalDate.now().minusDays(13);
        Map<LocalDate, BigDecimal> hoursByDate = logs.stream()
                .filter(l -> l.getWorkDate() != null && !l.getWorkDate().isBefore(start))
                .collect(Collectors.groupingBy(PmWorklog::getWorkDate,
                        Collectors.reducing(BigDecimal.ZERO,
                                l -> l.getHours() == null ? BigDecimal.ZERO : l.getHours(), BigDecimal::add)));
        List<Map<String, Object>> trend = new ArrayList<>();
        DateTimeFormatter dayFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        for (int i = 0; i < 14; i++) {
            LocalDate date = start.plusDays(i);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", date.format(dayFormatter));
            item.put("hours", hoursByDate.getOrDefault(date, BigDecimal.ZERO));
            trend.add(item);
        }
        result.put("worklogTrend", trend);

        List<Map<String, Object>> projectProgress = new ArrayList<>();
        for (PmProject project : projects) {
            List<PmTask> projectTasks = tasks.stream()
                    .filter(t -> project.getId() != null && project.getId().equals(t.getProjectId()))
                    .collect(Collectors.toList());
            long projectDone = projectTasks.stream()
                    .filter(t -> "done".equals(t.getStatus()) || "closed".equals(t.getStatus())).count();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", project.getId());
            row.put("name", project.getName());
            row.put("phase", project.getPhase());
            row.put("status", project.getStatus());
            row.put("taskTotal", projectTasks.size());
            row.put("taskDone", projectDone);
            row.put("bugActive", bugs.stream()
                    .filter(b -> project.getId() != null && project.getId().equals(b.getProjectId())
                            && "active".equals(b.getStatus())).count());
            row.put("progress", projectTasks.isEmpty() ? 0
                    : Math.round(projectDone * 100.0 / projectTasks.size()));
            projectProgress.add(row);
        }
        projectProgress.sort((a, b) -> Long.compare(
                ((Number) b.get("taskTotal")).longValue(), ((Number) a.get("taskTotal")).longValue()));
        result.put("projectProgress", projectProgress);

        // 滚动动态：新增缺陷/任务/工时/发布/项目
        List<Object[]> events = new ArrayList<>();
        DateTimeFormatter minuteFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm");
        DateTimeFormatter dayOnlyFormatter = DateTimeFormatter.ofPattern("MM-dd");
        for (PmBug bug : bugs) {
            if (bug.getSys001() == null) {
                continue;
            }
            events.add(new Object[]{bug.getSys001(), "bug",
                    actorName(userNames, bug.getOpenedBy()) + "新增缺陷「" + text(bug.getTitle()) + "」",
                    bug.getSys001().format(minuteFormatter)});
        }
        for (PmTask task : tasks) {
            if (task.getSys001() == null) {
                continue;
            }
            events.add(new Object[]{task.getSys001(), "task",
                    actorName(userNames, task.getOpenedBy()) + "新增任务「" + text(task.getName()) + "」",
                    task.getSys001().format(minuteFormatter)});
        }
        for (PmWorklog log : logs) {
            if (log.getWorkDate() == null) {
                continue;
            }
            String hours = log.getHours() == null ? "0" : log.getHours().stripTrailingZeros().toPlainString();
            String projectSuffix = log.getProjectName() == null || log.getProjectName().isEmpty()
                    ? "" : "（" + log.getProjectName() + "）";
            events.add(new Object[]{log.getWorkDate().atStartOfDay(), "worklog",
                    actorName(userNames, log.getUserId()) + "登记工时 " + hours + " 小时" + projectSuffix,
                    log.getWorkDate().format(dayOnlyFormatter)});
        }
        for (PmRelease release : releases) {
            if (release.getSys001() == null) {
                continue;
            }
            events.add(new Object[]{release.getSys001(), "release",
                    "创建发布「" + text(release.getName()) + "」",
                    release.getSys001().format(minuteFormatter)});
        }
        for (PmProject project : projects) {
            if (project.getSys001() == null) {
                continue;
            }
            events.add(new Object[]{project.getSys001(), "project",
                    actorName(userNames, project.getManagerId()) + "创建项目「" + text(project.getName()) + "」",
                    project.getSys001().format(minuteFormatter)});
        }
        events.sort((a, b) -> ((LocalDateTime) b[0]).compareTo((LocalDateTime) a[0]));
        List<Map<String, Object>> activities = new ArrayList<>();
        for (int i = 0; i < Math.min(20, events.size()); i++) {
            Object[] event = events.get(i);
            Map<String, Object> activity = new LinkedHashMap<>();
            activity.put("type", event[1]);
            activity.put("content", event[2]);
            activity.put("time", event[3]);
            activities.add(activity);
        }
        result.put("activities", activities);
        return R.ok(result);
    }

    private String actorName(Map<Long, String> userNames, Long userId) {
        if (userId == null) {
            return "";
        }
        String name = userNames.get(userId);
        return name == null || name.isEmpty() ? "" : name + " ";
    }

    private String text(String value) {
        return value == null || value.isEmpty() ? "未命名" : value;
    }

    // ==================== 统计(经理) ====================

    /** 按人汇总：任务数/预计工时/实际工时/缺陷完成情况 */
    @GetMapping("/stat/workload")
    public R<List<Map<String, Object>>> workload(@RequestParam(required = false) Long projectId) {
        QueryWrapper taskWrapper = QueryWrapper.create();
        QueryWrapper bugWrapper = QueryWrapper.create();
        QueryWrapper logWrapper = QueryWrapper.create();
        if (projectId != null) {
            taskWrapper.and(PM_TASK.PROJECT_ID.eq(projectId));
            bugWrapper.and(PM_BUG.PROJECT_ID.eq(projectId));
            logWrapper.and(PM_WORKLOG.PROJECT_ID.eq(projectId));
        }
        List<PmTask> tasks = pmTaskDao.selectListByQuery(taskWrapper);
        List<PmBug> bugs = pmBugDao.selectListByQuery(bugWrapper);
        List<PmWorklog> logs = pmWorklogDao.selectListByQuery(logWrapper);
        Set<Long> userIds = new java.util.HashSet<>();
        tasks.forEach(t -> {
            if (t.getAssignedTo() != null) {
                userIds.add(t.getAssignedTo());
            }
        });
        bugs.forEach(b -> {
            if (b.getAssignedTo() != null) {
                userIds.add(b.getAssignedTo());
            }
        });
        logs.forEach(l -> {
            if (l.getUserId() != null) {
                userIds.add(l.getUserId());
            }
        });
        Map<Long, PmUser> userMap = userIds.isEmpty() ? new HashMap<>()
                : pmUserDao.selectListByIds(userIds).stream()
                .collect(Collectors.toMap(PmUser::getId, u -> u, (a, b) -> a));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Long userId : userIds) {
            PmUser user = userMap.get(userId);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", userId);
            row.put("realName", user == null ? String.valueOf(userId) : user.getRealName());
            row.put("role", user == null ? "" : user.getRole());
            List<PmTask> myTasks = tasks.stream().filter(t -> userId.equals(t.getAssignedTo())).collect(Collectors.toList());
            row.put("taskTotal", myTasks.size());
            row.put("taskDone", myTasks.stream().filter(t -> "done".equals(t.getStatus()) || "closed".equals(t.getStatus())).count());
            row.put("estimateHours", myTasks.stream().map(PmTask::getEstimateHours)
                    .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
            row.put("actualHours", logs.stream().filter(l -> userId.equals(l.getUserId()))
                    .map(PmWorklog::getHours).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
            List<PmBug> myBugs = bugs.stream().filter(b -> userId.equals(b.getAssignedTo())).collect(Collectors.toList());
            row.put("bugTotal", myBugs.size());
            row.put("bugResolved", myBugs.stream().filter(b -> "resolved".equals(b.getStatus()) || "closed".equals(b.getStatus())).count());
            row.put("bugClosed", myBugs.stream().filter(b -> "closed".equals(b.getStatus())).count());
            row.put("bugActive", myBugs.stream().filter(b -> "active".equals(b.getStatus())).count());
            rows.add(row);
        }
        rows.sort(Comparator.comparing(r -> String.valueOf(r.get("realName"))));
        return R.ok(rows);
    }

    /** 缺陷完成情况统计 */
    @GetMapping("/stat/bug")
    public R<Map<String, Object>> bugStat(@RequestParam(required = false) Long projectId) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (projectId != null) {
            wrapper.and(PM_BUG.PROJECT_ID.eq(projectId));
        }
        List<PmBug> bugs = pmBugDao.selectListByQuery(wrapper);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", bugs.size());
        result.put("active", bugs.stream().filter(b -> "active".equals(b.getStatus())).count());
        result.put("resolved", bugs.stream().filter(b -> "resolved".equals(b.getStatus())).count());
        result.put("closed", bugs.stream().filter(b -> "closed".equals(b.getStatus())).count());
        result.put("fixed", bugs.stream().filter(b -> "fixed".equals(b.getResolution())).count());
        result.put("bydesign", bugs.stream().filter(b -> "bydesign".equals(b.getResolution())).count());
        result.put("notrepro", bugs.stream().filter(b -> "notrepro".equals(b.getResolution())).count());
        result.put("duplicate", bugs.stream().filter(b -> "duplicate".equals(b.getResolution())).count());
        Map<Long, List<PmBug>> byUser = bugs.stream()
                .filter(b -> b.getAssignedTo() != null)
                .collect(Collectors.groupingBy(PmBug::getAssignedTo));
        List<Map<String, Object>> users = new ArrayList<>();
        Map<Long, PmUser> userMap = byUser.isEmpty() ? new HashMap<>()
                : pmUserDao.selectListByIds(byUser.keySet()).stream()
                .collect(Collectors.toMap(PmUser::getId, u -> u, (a, b) -> a));
        for (Map.Entry<Long, List<PmBug>> entry : byUser.entrySet()) {
            PmUser user = userMap.get(entry.getKey());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", entry.getKey());
            row.put("realName", user == null ? String.valueOf(entry.getKey()) : user.getRealName());
            row.put("total", entry.getValue().size());
            row.put("resolved", entry.getValue().stream().filter(b -> "resolved".equals(b.getStatus()) || "closed".equals(b.getStatus())).count());
            row.put("closed", entry.getValue().stream().filter(b -> "closed".equals(b.getStatus())).count());
            row.put("active", entry.getValue().stream().filter(b -> "active".equals(b.getStatus())).count());
            users.add(row);
        }
        users.sort(Comparator.comparing(r -> String.valueOf(r.get("realName"))));
        result.put("users", users);
        return R.ok(result);
    }

    /** 项目概览(项目详情聚合) */
    @GetMapping("/project/overview/{id}")
    public R<Map<String, Object>> projectOverview(@PathVariable Long id) {
        PmProject project = pmProjectDao.selectOneById(id);
        if (project == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("project", project);
        result.put("taskTotal", pmTaskDao.selectCountByQuery(QueryWrapper.create().where(PM_TASK.PROJECT_ID.eq(id))));
        result.put("taskDone", pmTaskDao.selectCountByQuery(QueryWrapper.create()
                .where(PM_TASK.PROJECT_ID.eq(id).and(PM_TASK.STATUS.in("done", "closed")))));
        result.put("bugTotal", pmBugDao.selectCountByQuery(QueryWrapper.create().where(PM_BUG.PROJECT_ID.eq(id))));
        result.put("bugActive", pmBugDao.selectCountByQuery(QueryWrapper.create()
                .where(PM_BUG.PROJECT_ID.eq(id).and(PM_BUG.STATUS.eq("active")))));
        result.put("fileCount", pmFileDao.selectCountByQuery(QueryWrapper.create().where(PM_FILE.PROJECT_ID.eq(id))));
        List<PmWorklog> logs = pmWorklogDao.selectListByQuery(QueryWrapper.create().where(PM_WORKLOG.PROJECT_ID.eq(id)));
        result.put("actualHours", logs.stream().map(PmWorklog::getHours)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        List<PmTask> tasks = pmTaskDao.selectListByQuery(QueryWrapper.create().where(PM_TASK.PROJECT_ID.eq(id)));
        result.put("estimateHours", tasks.stream().map(PmTask::getEstimateHours)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
        return R.ok(result);
    }

    /** 项目工作台/详情聚合：基本信息+产品+需求+任务+缺陷+用例+工时+成员+动态 */
    @GetMapping("/project/workbench/{id}")
    public R<Map<String, Object>> projectWorkbench(@PathVariable Long id) {
        PmProject project = pmProjectDao.selectOneById(id);
        if (project == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        if (project.getProgramId() != null) {
            PmProgram program = pmProgramDao.selectOneById(project.getProgramId());
            project.setProgramName(program == null ? "" : program.getName());
        }
        if (project.getManagerId() != null) {
            PmUser manager = pmUserDao.selectOneById(project.getManagerId());
            project.setManagerName(manager == null ? "" : manager.getRealName());
        }
        // 关联产品
        List<Long> productIds = pmProjectProductDao.selectListByQuery(QueryWrapper.create()
                        .where(PM_PROJECT_PRODUCT.PROJECT_ID.eq(id))).stream()
                .map(PmProjectProduct::getProductId).filter(Objects::nonNull).distinct()
                .collect(Collectors.toList());
        project.setProductIds(productIds);
        List<PmProduct> products = productIds.isEmpty() ? List.of() : pmProductDao.selectListByIds(productIds);
        Map<Long, String> productNames = products.stream()
                .collect(Collectors.toMap(PmProduct::getId, PmProduct::getName, (a, b) -> a));
        // 模块/计划
        List<PmModule> modules = productIds.isEmpty() ? List.of()
                : pmModuleDao.selectListByQuery(QueryWrapper.create()
                .where(PM_MODULE.PRODUCT_ID.in(productIds)).orderBy(PM_MODULE.SORT, true));
        modules.forEach(m -> m.setProductName(productNames.get(m.getProductId())));
        List<PmPlan> plans = productIds.isEmpty() ? List.of()
                : pmPlanDao.selectListByQuery(QueryWrapper.create()
                .where(PM_PLAN.PRODUCT_ID.in(productIds)).orderBy(PM_PLAN.ID, false));
        plans.forEach(p -> p.setProductName(productNames.get(p.getProductId())));
        // 需求：项目直接关联 + 关联产品下的需求
        List<Long> linkedStoryIds = pmProjectStoryDao.selectListByQuery(QueryWrapper.create()
                        .where(PM_PROJECT_STORY.PROJECT_ID.eq(id))).stream()
                .map(PmProjectStory::getStoryId).filter(Objects::nonNull).distinct()
                .collect(Collectors.toList());
        QueryWrapper storyWrapper = QueryWrapper.create();
        if (!linkedStoryIds.isEmpty() && !productIds.isEmpty()) {
            storyWrapper.where(PM_STORY.ID.in(linkedStoryIds).or(PM_STORY.PRODUCT_ID.in(productIds)));
        } else if (!linkedStoryIds.isEmpty()) {
            storyWrapper.where(PM_STORY.ID.in(linkedStoryIds));
        } else if (!productIds.isEmpty()) {
            storyWrapper.where(PM_STORY.PRODUCT_ID.in(productIds));
        } else {
            storyWrapper.where(PM_STORY.ID.eq(-1L));
        }
        storyWrapper.orderBy(PM_STORY.ID, false);
        List<PmStory> stories = pmStoryDao.selectListByQuery(storyWrapper);
        fillStories(stories);
        // 任务/缺陷
        List<PmTask> tasks = pmTaskDao.selectListByQuery(QueryWrapper.create()
                .where(PM_TASK.PROJECT_ID.eq(id)).orderBy(PM_TASK.ID, false));
        fillTasks(tasks);
        List<PmBug> bugs = pmBugDao.selectListByQuery(QueryWrapper.create()
                .where(PM_BUG.PROJECT_ID.eq(id)).orderBy(PM_BUG.ID, false));
        fillBugs(bugs);
        // 用例(按关联产品)
        List<PmCase> cases = productIds.isEmpty() ? List.of()
                : pmCaseDao.selectListByQuery(QueryWrapper.create()
                .where(PM_CASE.PRODUCT_ID.in(productIds)).orderBy(PM_CASE.ID, false));
        fillCases(cases);
        // 团队成员
        List<PmTeam> members = pmTeamDao.selectListByQuery(QueryWrapper.create()
                .where(PM_TEAM.PROJECT_ID.eq(id)).orderBy(PM_TEAM.ID, true));
        if (!members.isEmpty()) {
            Map<Long, PmUser> userMap = loadUserMap(members.stream()
                    .map(PmTeam::getUserId).filter(Objects::nonNull).collect(Collectors.toList()));
            members.forEach(t -> {
                PmUser u = userMap.get(t.getUserId());
                t.setUserName(u == null ? "" : u.getUsername());
                t.setRealName(u == null ? "" : u.getRealName());
            });
        }
        // 工时
        List<PmWorklog> worklogs = pmWorklogDao.selectListByQuery(QueryWrapper.create()
                .where(PM_WORKLOG.PROJECT_ID.eq(id))
                .orderBy(PM_WORKLOG.WORK_DATE, false).orderBy(PM_WORKLOG.ID, false));
        fillWorklogs(worklogs);
        BigDecimal actualHours = worklogs.stream().map(PmWorklog::getHours)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        // 每人工时汇总
        Map<Long, BigDecimal> userHours = new LinkedHashMap<>();
        Map<Long, String> worklogUserNames = new HashMap<>();
        for (PmWorklog log : worklogs) {
            if (log.getUserId() == null || log.getHours() == null) {
                continue;
            }
            userHours.merge(log.getUserId(), log.getHours(), BigDecimal::add);
            String name = log.getRealName();
            if (name == null || name.isEmpty()) {
                name = log.getUserName();
            }
            worklogUserNames.putIfAbsent(log.getUserId(), name == null ? "" : name);
        }
        List<Map<String, Object>> memberHours = userHours.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .map(entry -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("userId", entry.getKey());
                    item.put("name", worklogUserNames.getOrDefault(entry.getKey(), ""));
                    item.put("hours", entry.getValue());
                    return item;
                }).collect(Collectors.toList());
        LocalDate today = LocalDate.now();
        // 任务排期(甘特图)：创建/完成时间 + 工时登记起止
        Map<Long, LocalDate> taskFirstWork = new HashMap<>();
        Map<Long, LocalDate> taskLastWork = new HashMap<>();
        for (PmWorklog log : worklogs) {
            if (log.getTaskId() == null || log.getWorkDate() == null) {
                continue;
            }
            taskFirstWork.merge(log.getTaskId(), log.getWorkDate(),
                    (a, b) -> a.isBefore(b) ? a : b);
            taskLastWork.merge(log.getTaskId(), log.getWorkDate(),
                    (a, b) -> a.isAfter(b) ? a : b);
        }
        List<Map<String, Object>> taskSchedules = new ArrayList<>();
        for (PmTask task : tasks) {
            LocalDate start = task.getSys001() == null ? null : task.getSys001().toLocalDate();
            if (start == null) {
                start = taskFirstWork.get(task.getId());
            }
            if (start == null) {
                start = today;
            }
            LocalDate end = task.getFinishedTime() == null ? null : task.getFinishedTime().toLocalDate();
            if (end == null) {
                end = taskLastWork.get(task.getId());
            }
            if (end == null) {
                end = start;
            }
            if (end.isBefore(start)) {
                end = start;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", task.getId());
            item.put("name", task.getName());
            item.put("status", task.getStatus());
            item.put("assignee", task.getAssignedToName());
            item.put("startDate", start.toString());
            item.put("endDate", end.toString());
            item.put("estimateHours", task.getEstimateHours());
            item.put("actualHours", task.getActualHours());
            taskSchedules.add(item);
        }
        BigDecimal taskEstimateHours = tasks.stream().map(PmTask::getEstimateHours)
                .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
        long taskDone = tasks.stream()
                .filter(t -> "done".equals(t.getStatus()) || "closed".equals(t.getStatus())).count();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("productCount", products.size());
        stats.put("moduleCount", modules.size());
        stats.put("planCount", plans.size());
        stats.put("storyTotal", stories.size());
        stats.put("storyDraft", stories.stream().filter(s -> "draft".equals(s.getStatus())).count());
        stats.put("storyActive", stories.stream().filter(s -> "active".equals(s.getStatus())).count());
        stats.put("storyClosed", stories.stream().filter(s -> "closed".equals(s.getStatus())).count());
        stats.put("taskTotal", tasks.size());
        stats.put("taskWait", tasks.stream().filter(t -> "wait".equals(t.getStatus())).count());
        stats.put("taskDoing", tasks.stream().filter(t -> "doing".equals(t.getStatus())).count());
        stats.put("taskDone", tasks.stream().filter(t -> "done".equals(t.getStatus())).count());
        stats.put("taskClosed", tasks.stream().filter(t -> "closed".equals(t.getStatus())).count());
        stats.put("taskRate", tasks.isEmpty() ? 0 : Math.round(taskDone * 1000.0 / tasks.size()) / 10.0);
        stats.put("bugTotal", bugs.size());
        stats.put("bugActive", bugs.stream().filter(b -> "active".equals(b.getStatus())).count());
        stats.put("bugResolved", bugs.stream().filter(b -> "resolved".equals(b.getStatus())).count());
        stats.put("bugClosed", bugs.stream().filter(b -> "closed".equals(b.getStatus())).count());
        stats.put("caseTotal", cases.size());
        stats.put("casePass", cases.stream().filter(c -> "pass".equals(c.getLastResult())).count());
        stats.put("caseFail", cases.stream().filter(c -> "fail".equals(c.getLastResult())).count());
        stats.put("caseBlocked", cases.stream().filter(c -> "blocked".equals(c.getLastResult())).count());
        stats.put("caseNone", cases.stream().filter(c -> c.getLastResult() == null
                || c.getLastResult().isEmpty() || "none".equals(c.getLastResult())).count());
        stats.put("memberCount", members.size());
        stats.put("estimateHours", project.getEstimateHours() == null ? taskEstimateHours : project.getEstimateHours());
        stats.put("taskEstimateHours", taskEstimateHours);
        stats.put("actualHours", actualHours);
        // 近期动态
        Map<Long, String> userNames = new HashMap<>();
        for (PmUser user : pmUserDao.selectListByQuery(QueryWrapper.create())) {
            String name = user.getRealName();
            userNames.put(user.getId(), name == null || name.isEmpty() ? user.getUsername() : name);
        }
        List<Object[]> events = new ArrayList<>();
        DateTimeFormatter minuteFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm");
        DateTimeFormatter dayFormatter = DateTimeFormatter.ofPattern("MM-dd");
        for (PmStory story : stories) {
            if (story.getSys001() == null) {
                continue;
            }
            events.add(new Object[]{story.getSys001(), "story",
                    "新增需求「" + text(story.getTitle()) + "」", story.getSys001().format(minuteFormatter)});
        }
        for (PmTask task : tasks) {
            if (task.getSys001() == null) {
                continue;
            }
            events.add(new Object[]{task.getSys001(), "task",
                    actorName(userNames, task.getOpenedBy()) + "新增任务「" + text(task.getName()) + "」",
                    task.getSys001().format(minuteFormatter)});
        }
        for (PmBug bug : bugs) {
            if (bug.getSys001() == null) {
                continue;
            }
            events.add(new Object[]{bug.getSys001(), "bug",
                    actorName(userNames, bug.getOpenedBy()) + "新增缺陷「" + text(bug.getTitle()) + "」",
                    bug.getSys001().format(minuteFormatter)});
        }
        for (PmWorklog log : worklogs) {
            if (log.getWorkDate() == null) {
                continue;
            }
            String hours = log.getHours() == null ? "0" : log.getHours().stripTrailingZeros().toPlainString();
            events.add(new Object[]{log.getWorkDate().atStartOfDay(), "worklog",
                    actorName(userNames, log.getUserId()) + "登记工时 " + hours + " 小时",
                    log.getWorkDate().format(dayFormatter)});
        }
        events.sort((a, b) -> ((LocalDateTime) b[0]).compareTo((LocalDateTime) a[0]));
        List<Map<String, Object>> activities = new ArrayList<>();
        for (int i = 0; i < Math.min(20, events.size()); i++) {
            Object[] event = events.get(i);
            Map<String, Object> activity = new LinkedHashMap<>();
            activity.put("type", event[1]);
            activity.put("content", event[2]);
            activity.put("time", event[3]);
            activities.add(activity);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("project", project);
        result.put("products", products);
        result.put("modules", modules);
        result.put("plans", plans);
        result.put("stories", stories);
        result.put("tasks", tasks);
        result.put("bugs", bugs);
        result.put("cases", cases);
        result.put("members", members);
        result.put("worklogs", worklogs.size() > 50 ? worklogs.subList(0, 50) : worklogs);
        result.put("memberHours", memberHours);
        result.put("taskSchedules", taskSchedules);
        result.put("stats", stats);
        result.put("activities", activities);
        return R.ok(result);
    }

    // ==================== 工时记录 ====================

    @GetMapping("/worklog/page")
    public R<PageResult<PmWorklog>> worklogPage(PageQuery pageQuery,
                                                @RequestParam(required = false) Long projectId,
                                                @RequestParam(required = false) Long userId,
                                                @RequestParam(required = false) String month) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (projectId != null) {
            wrapper.and(PM_WORKLOG.PROJECT_ID.eq(projectId));
        }
        if (userId != null) {
            wrapper.and(PM_WORKLOG.USER_ID.eq(userId));
        }
        if (month != null && month.matches("\\d{4}-\\d{2}")) {
            YearMonth ym = YearMonth.parse(month);
            wrapper.and(PM_WORKLOG.WORK_DATE.ge(ym.atDay(1)))
                    .and(PM_WORKLOG.WORK_DATE.le(ym.atEndOfMonth()));
        }
        wrapper.orderBy(PM_WORKLOG.WORK_DATE, false);
        Page<PmWorklog> page = pmWorklogDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillWorklogs(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 登记工时(本人；经理可代登) */
    @PostMapping("/worklog")
    public R<Void> saveWorklog(@RequestBody PmWorklog worklog) {
        auth.requireRole("dev", "tester", "manager", "product", "owner");
        worklog.setId(null);
        worklog.setSys001(java.time.LocalDateTime.now());
        worklog.setSys005(1);
        boolean isManagerRole;
        PmUser me = auth.currentPmUser();
        isManagerRole = me == null || "manager".equals(me.getRole()) || "admin".equals(me.getRole());
        if (worklog.getUserId() == null || !isManagerRole) {
            worklog.setUserId(auth.currentPmUserId());
        }
        if (worklog.getWorkDate() == null) {
            worklog.setWorkDate(LocalDate.now());
        }
        boolean ok = pmWorklogDao.insert(worklog) > 0;
        if (ok && worklog.getTaskId() != null) {
            lifecycleService.log("task", worklog.getTaskId(), "worklog", null,
                    worklog.getUserId(), worklog.getHours(), worklog.getContent());
        }
        return ok ? R.ok() : R.fail();
    }

    @PostMapping("/worklog/remove/{id}")
    public R<Void> removeWorklog(@PathVariable Long id) {
        PmWorklog log = pmWorklogDao.selectOneById(id);
        if (log == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        PmUser me = auth.currentPmUser();
        boolean isManagerRole = me == null || "manager".equals(me.getRole()) || "admin".equals(me.getRole());
        if (!isManagerRole && (me == null || !me.getId().equals(log.getUserId()))) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "只能删除自己的工时记录");
        }
        return pmWorklogDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    /** 日历视图：某月按日汇总工时(userId空=本人) */
    @GetMapping("/worklog/calendar")
    public R<List<Map<String, Object>>> worklogCalendar(@RequestParam String month,
                                                        @RequestParam(required = false) Long projectId,
                                                        @RequestParam(required = false) Long userId) {
        if (!month.matches("\\d{4}-\\d{2}")) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "月份格式应为yyyy-MM");
        }
        Long target = userId != null ? userId : auth.currentPmUserId();
        YearMonth ym = YearMonth.parse(month);
        QueryWrapper wrapper = QueryWrapper.create()
                .where(PM_WORKLOG.USER_ID.eq(target))
                .and(PM_WORKLOG.WORK_DATE.ge(ym.atDay(1)))
                .and(PM_WORKLOG.WORK_DATE.le(ym.atEndOfMonth()));
        if (projectId != null) {
            wrapper.and(PM_WORKLOG.PROJECT_ID.eq(projectId));
        }
        List<PmWorklog> logs = pmWorklogDao.selectListByQuery(wrapper);
        Map<LocalDate, BigDecimal> byDate = logs.stream()
                .filter(l -> l.getWorkDate() != null)
                .collect(Collectors.groupingBy(PmWorklog::getWorkDate,
                        LinkedHashMap::new,
                        Collectors.reducing(BigDecimal.ZERO, l -> l.getHours() == null ? BigDecimal.ZERO : l.getHours(), BigDecimal::add)));
        List<Map<String, Object>> result = new ArrayList<>();
        byDate.forEach((date, hours) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")));
            item.put("hours", hours);
            result.add(item);
        });
        return R.ok(result);
    }

    // ==================== 项目文件 ====================

    @GetMapping("/file/page")
    public R<PageResult<PmFile>> filePage(PageQuery pageQuery,
                                          @RequestParam(required = false) Long projectId,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String fileCategory) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (projectId != null) {
            wrapper.and(PM_FILE.PROJECT_ID.eq(projectId));
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(PM_FILE.FILE_NAME.like(keyword));
        }
        if (fileCategory != null && !fileCategory.isEmpty()) {
            wrapper.and(PM_FILE.FILE_CATEGORY.eq(fileCategory));
        }
        wrapper.orderBy(PM_FILE.ID, false);
        Page<PmFile> page = pmFileDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        fillFiles(page.getRecords());
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping("/file")
    public R<Void> saveFile(@RequestBody PmFile file) {
        auth.requireRole("manager", "dev", "tester", "product");
        file.setId(null);
        file.setSys001(java.time.LocalDateTime.now());
        file.setSys005(1);
        file.setUploaderId(auth.currentPmUserId());
        return pmFileDao.insert(file) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/file/remove/{id}")
    public R<Void> removeFile(@PathVariable Long id) {
        PmFile file = pmFileDao.selectOneById(id);
        if (file == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        PmUser me = auth.currentPmUser();
        boolean isManagerRole = me == null || "manager".equals(me.getRole()) || "admin".equals(me.getRole());
        if (!isManagerRole && (me == null || !me.getId().equals(file.getUploaderId()))) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "只能删除自己上传的文件");
        }
        return pmFileDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 名称回填 ====================

    private Map<Long, PmUser> loadUserMap(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return pmUserDao.selectListByIds(ids.stream().distinct().collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(PmUser::getId, u -> u, (a, b) -> a));
    }

    private void fillStories(List<PmStory> stories) {
        if (stories == null || stories.isEmpty()) {
            return;
        }
        List<Long> productIds = stories.stream()
                .map(PmStory::getProductId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<Long> moduleIds = stories.stream()
                .map(PmStory::getModuleId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<Long> planIds = stories.stream()
                .map(PmStory::getPlanId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> productMap = productIds.isEmpty() ? new HashMap<>()
                : pmProductDao.selectListByIds(productIds).stream()
                .collect(Collectors.toMap(PmProduct::getId, PmProduct::getName, (a, b) -> a));
        Map<Long, String> moduleMap = moduleIds.isEmpty() ? new HashMap<>()
                : pmModuleDao.selectListByIds(moduleIds).stream()
                .collect(Collectors.toMap(PmModule::getId, PmModule::getName, (a, b) -> a));
        Map<Long, String> planMap = planIds.isEmpty() ? new HashMap<>()
                : pmPlanDao.selectListByIds(planIds).stream()
                .collect(Collectors.toMap(PmPlan::getId, PmPlan::getTitle, (a, b) -> a));
        stories.forEach(s -> {
            s.setProductName(productMap.get(s.getProductId()));
            s.setModuleName(moduleMap.get(s.getModuleId()));
            s.setPlanTitle(planMap.get(s.getPlanId()));
        });
    }

    private void fillCases(List<PmCase> cases) {
        if (cases == null || cases.isEmpty()) {
            return;
        }
        List<Long> productIds = cases.stream()
                .map(PmCase::getProductId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<Long> moduleIds = cases.stream()
                .map(PmCase::getModuleId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> productMap = productIds.isEmpty() ? new HashMap<>()
                : pmProductDao.selectListByIds(productIds).stream()
                .collect(Collectors.toMap(PmProduct::getId, PmProduct::getName, (a, b) -> a));
        Map<Long, String> moduleMap = moduleIds.isEmpty() ? new HashMap<>()
                : pmModuleDao.selectListByIds(moduleIds).stream()
                .collect(Collectors.toMap(PmModule::getId, PmModule::getName, (a, b) -> a));
        Map<Long, PmUser> userMap = loadUserMap(cases.stream()
                .map(PmCase::getExecutedBy).filter(Objects::nonNull).collect(Collectors.toList()));
        cases.forEach(c -> {
            c.setProductName(productMap.get(c.getProductId()));
            c.setModuleName(moduleMap.get(c.getModuleId()));
            PmUser user = userMap.get(c.getExecutedBy());
            c.setExecutedByName(user == null ? "" : user.getRealName());
        });
    }

    private void fillTasks(List<PmTask> tasks) {
        if (tasks == null || tasks.isEmpty()) {
            return;
        }
        Map<Long, PmUser> userMap = loadUserMap(tasks.stream()
                .map(PmTask::getAssignedTo).filter(Objects::nonNull).collect(Collectors.toList()));
        List<Long> storyIds = tasks.stream()
                .map(PmTask::getStoryId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> storyMap = storyIds.isEmpty() ? new HashMap<>()
                : pmStoryDao.selectListByIds(storyIds).stream()
                .collect(Collectors.toMap(PmStory::getId, PmStory::getTitle, (a, b) -> a));
        List<Long> projectIds = tasks.stream()
                .map(PmTask::getProjectId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> projectMap = projectIds.isEmpty() ? new HashMap<>()
                : pmProjectDao.selectListByIds(projectIds).stream()
                .collect(Collectors.toMap(PmProject::getId, PmProject::getName, (a, b) -> a));
        List<Long> taskIds = tasks.stream()
                .map(PmTask::getId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, BigDecimal> hoursMap = taskIds.isEmpty() ? new HashMap<>()
                : pmWorklogDao.selectListByQuery(QueryWrapper.create()
                        .where(PM_WORKLOG.TASK_ID.in(taskIds))).stream()
                .filter(l -> l.getTaskId() != null && l.getHours() != null)
                .collect(Collectors.toMap(PmWorklog::getTaskId, PmWorklog::getHours, BigDecimal::add));
        tasks.forEach(t -> {
            PmUser u = userMap.get(t.getAssignedTo());
            t.setAssignedToName(u == null ? "" : u.getRealName());
            t.setStoryTitle(storyMap.get(t.getStoryId()));
            t.setProjectName(projectMap.get(t.getProjectId()));
            t.setActualHours(hoursMap.getOrDefault(t.getId(), BigDecimal.ZERO));
        });
    }

    private void fillBugs(List<PmBug> bugs) {
        if (bugs == null || bugs.isEmpty()) {
            return;
        }
        Map<Long, PmUser> userMap = loadUserMap(bugs.stream().flatMap(b -> java.util.stream.Stream.of(
                b.getOpenedBy(), b.getAssignedTo(), b.getResolvedBy()))
                .filter(Objects::nonNull).collect(Collectors.toList()));
        bugs.forEach(b -> {
            PmUser opened = userMap.get(b.getOpenedBy());
            PmUser assigned = userMap.get(b.getAssignedTo());
            PmUser resolved = userMap.get(b.getResolvedBy());
            b.setOpenedByName(opened == null ? "" : opened.getRealName());
            b.setAssignedToName(assigned == null ? "" : assigned.getRealName());
            b.setResolvedByName(resolved == null ? "" : resolved.getRealName());
        });
    }

    private void fillWorklogs(List<PmWorklog> logs) {
        if (logs == null || logs.isEmpty()) {
            return;
        }
        Map<Long, PmUser> userMap = loadUserMap(logs.stream()
                .map(PmWorklog::getUserId).filter(Objects::nonNull).collect(Collectors.toList()));
        List<Long> projectIds = logs.stream()
                .map(PmWorklog::getProjectId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<Long> taskIds = logs.stream()
                .map(PmWorklog::getTaskId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        List<Long> storyIds = logs.stream()
                .map(PmWorklog::getStoryId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> projectMap = projectIds.isEmpty() ? new HashMap<>()
                : pmProjectDao.selectListByIds(projectIds).stream()
                .collect(Collectors.toMap(PmProject::getId, PmProject::getName, (a, b) -> a));
        Map<Long, String> taskMap = taskIds.isEmpty() ? new HashMap<>()
                : pmTaskDao.selectListByIds(taskIds).stream()
                .collect(Collectors.toMap(PmTask::getId, PmTask::getName, (a, b) -> a));
        Map<Long, String> storyMap = storyIds.isEmpty() ? new HashMap<>()
                : pmStoryDao.selectListByIds(storyIds).stream()
                .collect(Collectors.toMap(PmStory::getId, PmStory::getTitle, (a, b) -> a));
        logs.forEach(l -> {
            PmUser u = userMap.get(l.getUserId());
            l.setUserName(u == null ? "" : u.getUsername());
            l.setRealName(u == null ? "" : u.getRealName());
            l.setProjectName(projectMap.get(l.getProjectId()));
            l.setTaskName(taskMap.get(l.getTaskId()));
            l.setStoryTitle(storyMap.get(l.getStoryId()));
        });
    }

    private void fillFiles(List<PmFile> files) {
        if (files == null || files.isEmpty()) {
            return;
        }
        Map<Long, PmUser> userMap = loadUserMap(files.stream()
                .map(PmFile::getUploaderId).filter(Objects::nonNull).collect(Collectors.toList()));
        List<Long> projectIds = files.stream()
                .map(PmFile::getProjectId).filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, String> projectMap = projectIds.isEmpty() ? new HashMap<>()
                : pmProjectDao.selectListByIds(projectIds).stream()
                .collect(Collectors.toMap(PmProject::getId, PmProject::getName, (a, b) -> a));
        files.forEach(f -> {
            PmUser u = userMap.get(f.getUploaderId());
            f.setUploaderName(u == null ? "" : u.getRealName());
            f.setProjectName(projectMap.get(f.getProjectId()));
        });
    }
}
