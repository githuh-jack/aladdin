package com.aladdin.system.todo.service;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.dao.SysMessageDao;
import com.aladdin.system.dao.SysMessageReceiverDao;
import com.aladdin.system.entity.SysMessage;
import com.aladdin.system.entity.SysMessageReceiver;
import com.aladdin.system.todo.dao.TodoGroupDao;
import com.aladdin.system.todo.dao.TodoItemDao;
import com.aladdin.system.todo.dao.TodoNotificationDao;
import com.aladdin.system.todo.dao.TodoOccurrenceDao;
import com.aladdin.system.todo.dao.TodoReminderDao;
import com.aladdin.system.todo.entity.TodoGroup;
import com.aladdin.system.todo.entity.TodoItem;
import com.aladdin.system.todo.entity.TodoOccurrence;
import com.aladdin.system.todo.entity.TodoReminder;
import com.aladdin.system.todo.support.TodoRrule;
import com.aladdin.system.todo.vo.TodoCalendarItem;
import com.aladdin.system.todo.vo.TodoNotification;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 个人待办服务
 * 分组、颜色、定时提醒、RRULE 循环、日历与完成统计
 *
 * @author cles
 * @date 2026/12/24
 */
@Service
public class TodoService {

    private static final Logger log = LoggerFactory.getLogger(TodoService.class);

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 单次列表返回上限，个人数据量本身很小，这里只做兜底 */
    private static final int LIST_LIMIT = 500;
    private static final int MAX_GROUPS = 50;
    private static final int MAX_OFFSET_MINUTES = 10080;
    private static final int REMINDER_WINDOW_HOURS = 24;
    private static final int REMINDER_FIRE_LIMIT = 200;

    private final TodoGroupDao groupDao;
    private final TodoItemDao itemDao;
    private final TodoOccurrenceDao occurrenceDao;
    private final TodoReminderDao reminderDao;
    private final TodoNotificationDao notificationDao;
    private final SysMessageDao messageDao;
    private final SysMessageReceiverDao receiverDao;

    public TodoService(TodoGroupDao groupDao, TodoItemDao itemDao,
                       TodoOccurrenceDao occurrenceDao, TodoReminderDao reminderDao,
                       TodoNotificationDao notificationDao, SysMessageDao messageDao,
                       SysMessageReceiverDao receiverDao) {
        this.groupDao = groupDao;
        this.itemDao = itemDao;
        this.occurrenceDao = occurrenceDao;
        this.reminderDao = reminderDao;
        this.notificationDao = notificationDao;
        this.messageDao = messageDao;
        this.receiverDao = receiverDao;
    }

    // ==================== 分组 ====================

    /** 分组列表，附带未完成/已完成数量 */
    public List<TodoGroup> listGroups(Long userId) {
        List<TodoGroup> groups = groupDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId))
                .orderBy(new QueryColumn("sort"), true)
                .orderBy(new QueryColumn("id"), true));
        if (groups.isEmpty()) {
            return groups;
        }
        List<TodoItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId)));
        Map<Long, int[]> counter = new HashMap<>();
        for (TodoItem item : items) {
            if (item.getGroupId() == null) {
                continue;
            }
            int[] stat = counter.computeIfAbsent(item.getGroupId(), key -> new int[2]);
            if (Integer.valueOf(1).equals(item.getStatus())) {
                stat[1]++;
            } else {
                stat[0]++;
            }
        }
        for (TodoGroup group : groups) {
            int[] stat = counter.getOrDefault(group.getId(), new int[2]);
            group.setTodoCount(stat[0]);
            group.setDoneCount(stat[1]);
        }
        return groups;
    }

    /** 新增/修改分组 */
    public Long saveGroup(Long userId, TodoGroup group) {
        if (group == null || group.getName() == null || group.getName().isBlank()) {
            throw new BusinessException(GlobalErrorCode.FAIL, "分组名称不能为空");
        }
        String name = group.getName().trim();
        if (name.length() > 50) {
            throw new BusinessException(GlobalErrorCode.FAIL, "分组名称不能超过50个字符");
        }
        String color = group.getColor() == null || group.getColor().isBlank() ? "#1677ff" : group.getColor().trim();
        if (group.getId() == null) {
            long total = groupDao.selectCountByQuery(QueryWrapper.create()
                    .where(new QueryColumn("user_id").eq(userId)));
            if (total >= MAX_GROUPS) {
                throw new BusinessException(GlobalErrorCode.FAIL, "分组数量已达上限");
            }
            group.setUserId(userId);
            group.setName(name);
            group.setColor(color);
            group.setSort(group.getSort() == null ? (int) total + 1 : group.getSort());
            group.setSys001(LocalDateTime.now());
            group.setSys005(1);
            group.setSys006("todo");
            groupDao.insert(group);
            return group.getId();
        }
        TodoGroup existing = requireGroup(userId, group.getId());
        TodoGroup patch = new TodoGroup();
        patch.setId(existing.getId());
        patch.setName(name);
        patch.setColor(color);
        patch.setSort(group.getSort() == null ? existing.getSort() : group.getSort());
        groupDao.update(patch);
        return existing.getId();
    }

    /** 删除分组，组内事项回到未分组 */
    public void removeGroup(Long userId, Long id) {
        requireGroup(userId, id);
        itemDao.clearGroup(id, userId);
        groupDao.deleteById(id);
    }

    public void reorderGroups(Long userId, List<Long> ids) {
        if (ids == null) {
            return;
        }
        int index = 1;
        for (Long id : ids) {
            if (id != null) {
                groupDao.updateSort(id, userId, index++);
            }
        }
    }

    private TodoGroup requireGroup(Long userId, Long id) {
        TodoGroup group = id == null ? null : groupDao.selectOneById(id);
        if (group == null || !userId.equals(group.getUserId())
                || !Integer.valueOf(1).equals(group.getSys005())) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND, "分组不存在");
        }
        return group;
    }

    // ==================== 事项 ====================

    /**
     * 事项列表
     *
     * @param status 0待办 1已完成 null/负数表示全部
     * @param view   today/overdue/week/all，配合未完成状态做快捷筛选
     */
    public List<TodoItem> listItems(Long userId, Long groupId, Integer status, String keyword,
                                    String view, Boolean ungrouped) {
        QueryWrapper wrapper = QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId));
        if (groupId != null) {
            wrapper.and(new QueryColumn("group_id").eq(groupId));
        } else if (Boolean.TRUE.equals(ungrouped)) {
            wrapper.and(new QueryColumn("group_id").isNull());
        }
        if (status != null && status >= 0) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            String key = keyword.trim();
            wrapper.and(new QueryColumn("title").like(key).or(new QueryColumn("content").like(key)));
        }
        List<TodoItem> items = itemDao.selectListByQuery(wrapper);
        if (items.isEmpty()) {
            return items;
        }
        Map<Long, TodoGroup> groups = groupDao.selectListByQuery(QueryWrapper.create()
                        .where(new QueryColumn("user_id").eq(userId)))
                .stream().collect(Collectors.toMap(TodoGroup::getId, g -> g, (a, b) -> a));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        Map<String, TodoOccurrence> occurMap = loadOccurrenceMap(userId, todayStart.minusDays(31));
        Map<Long, Integer> doneTimes = new HashMap<>();
        for (TodoOccurrence occurrence : occurMap.values()) {
            if (Integer.valueOf(TodoOccurrence.STATUS_DONE).equals(occurrence.getStatus())) {
                doneTimes.merge(occurrence.getItemId(), 1, Integer::sum);
            }
        }
        List<TodoItem> result = new ArrayList<>();
        for (TodoItem item : items) {
            decorateItem(item, groups, occurMap, doneTimes, now, todayStart);
            if (matchView(item, view, now, todayStart)) {
                result.add(item);
            }
        }
        result.sort(itemComparator());
        return result.size() > LIST_LIMIT ? new ArrayList<>(result.subList(0, LIST_LIMIT)) : result;
    }

    private void decorateItem(TodoItem item, Map<Long, TodoGroup> groups,
                              Map<String, TodoOccurrence> occurMap,
                              Map<Long, Integer> doneTimes, LocalDateTime now,
                              LocalDateTime todayStart) {
        TodoGroup group = item.getGroupId() == null ? null : groups.get(item.getGroupId());
        if (group != null) {
            item.setGroupName(group.getName());
            item.setGroupColor(group.getColor());
        }
        item.setDoneTimes(doneTimes.getOrDefault(item.getId(), 0));
        if (isRecurring(item)) {
            LocalDateTime occur = nextOccurrenceSkipping(item, todayStart, occurMap);
            item.setNextOccurTime(occur);
            TodoOccurrence occurrence = occur == null ? null : occurMap.get(occurKey(item.getId(), occur));
            boolean done = occurrence != null
                    && Integer.valueOf(TodoOccurrence.STATUS_DONE).equals(occurrence.getStatus());
            item.setOccurDone(done);
            item.setOverdue(occur != null && occur.isBefore(now) && !done);
            return;
        }
        item.setNextOccurTime(item.getDueTime());
        boolean done = Integer.valueOf(1).equals(item.getStatus());
        item.setOccurDone(done);
        item.setOverdue(item.getDueTime() != null && item.getDueTime().isBefore(now) && !done);
    }

    private boolean matchView(TodoItem item, String view, LocalDateTime now, LocalDateTime todayStart) {
        if (view == null || view.isBlank() || "all".equals(view)) {
            return true;
        }
        LocalDateTime target = item.getNextOccurTime();
        switch (view) {
            case "today":
                // 今日视图包含已逾期事项，避免漏处理
                if (Boolean.TRUE.equals(item.getOverdue())) {
                    return true;
                }
                return target != null && target.toLocalDate().equals(LocalDate.now());
            case "overdue":
                return Boolean.TRUE.equals(item.getOverdue());
            case "week":
                if (Boolean.TRUE.equals(item.getOverdue())) {
                    return true;
                }
                return target != null && !target.isBefore(todayStart)
                        && target.isBefore(now.plusDays(7));
            case "done":
                return Integer.valueOf(1).equals(item.getStatus()) || Boolean.TRUE.equals(item.getOccurDone());
            default:
                return true;
        }
    }

    private Comparator<TodoItem> itemComparator() {
        return (a, b) -> {
            int overdueA = Boolean.TRUE.equals(a.getOverdue()) ? 0 : 1;
            int overdueB = Boolean.TRUE.equals(b.getOverdue()) ? 0 : 1;
            if (overdueA != overdueB) {
                return Integer.compare(overdueA, overdueB);
            }
            LocalDateTime timeA = a.getNextOccurTime();
            LocalDateTime timeB = b.getNextOccurTime();
            if (timeA != null && timeB == null) {
                return -1;
            }
            if (timeA == null && timeB != null) {
                return 1;
            }
            if (timeA != null && timeB != null) {
                int compare = timeA.compareTo(timeB);
                if (compare != 0) {
                    return compare;
                }
            }
            int priorityA = a.getPriority() == null ? 0 : a.getPriority();
            int priorityB = b.getPriority() == null ? 0 : b.getPriority();
            if (priorityA != priorityB) {
                return Integer.compare(priorityB, priorityA);
            }
            long idA = a.getId() == null ? 0 : a.getId();
            long idB = b.getId() == null ? 0 : b.getId();
            return Long.compare(idB, idA);
        };
    }

    /** 新增/修改事项，返回事项ID */
    public Long saveItem(Long userId, TodoItem item) {
        if (item == null || item.getTitle() == null || item.getTitle().isBlank()) {
            throw new BusinessException(GlobalErrorCode.FAIL, "待办标题不能为空");
        }
        if (item.getTitle().trim().length() > 200) {
            throw new BusinessException(GlobalErrorCode.FAIL, "待办标题不能超过200个字符");
        }
        if (item.getGroupId() != null) {
            requireGroup(userId, item.getGroupId());
        }
        String rrule = normalizeRrule(item.getRrule());
        if (!rrule.isEmpty() && item.getDueTime() == null) {
            throw new BusinessException(GlobalErrorCode.FAIL, "循环待办需设置开始时间");
        }
        if (item.getRruleUntil() != null && item.getDueTime() != null
                && item.getRruleUntil().isBefore(item.getDueTime())) {
            throw new BusinessException(GlobalErrorCode.FAIL, "循环结束时间不能早于开始时间");
        }
        item.setTitle(item.getTitle().trim());
        item.setRrule(rrule);
        item.setRemindOffsets(joinOffsets(parseOffsets(item.getRemindOffsets())));
        item.setPriority(item.getPriority() == null ? 0 : item.getPriority());
        item.setAllDay(item.getAllDay() == null ? 0 : item.getAllDay());
        item.setRemindEnabled(item.getRemindEnabled() == null ? 0 : item.getRemindEnabled());
        if (Integer.valueOf(1).equals(item.getRemindEnabled())
                && item.getDueTime() == null && item.getRemindTime() == null) {
            throw new BusinessException(GlobalErrorCode.FAIL, "开启提醒需设置到期时间或提醒时间");
        }
        item.setUserId(userId);
        if (item.getId() == null) {
            long total = itemDao.selectCountByQuery(QueryWrapper.create()
                    .where(new QueryColumn("user_id").eq(userId)));
            item.setStatus(item.getStatus() == null ? 0 : item.getStatus());
            item.setSort(item.getSort() == null ? (int) total + 1 : item.getSort());
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            item.setSys006("todo");
            itemDao.insert(item);
            return item.getId();
        }
        TodoItem existing = requireItem(userId, item.getId());
        item.setId(existing.getId());
        // 编辑时未显式传状态则保持原状态，避免把已完成事项改回待办
        item.setStatus(item.getStatus() == null ? existing.getStatus() : item.getStatus());
        item.setSort(item.getSort() == null ? existing.getSort() : item.getSort());
        itemDao.updateEditable(item);
        // 规则或提醒变化后清理旧的未触发提醒，交由调度任务按新规则重建
        reminderDao.deleteUnfiredByItem(item.getId());
        return item.getId();
    }

    public void removeItem(Long userId, Long id) {
        requireItem(userId, id);
        reminderDao.deleteUnfiredByItem(id);
        itemDao.deleteById(id);
    }

    /** 完成事项；循环事项需指定本次发生时间，未指定时取当前应完成的一次 */
    public void completeItem(Long userId, Long id, String occurTime) {
        TodoItem item = requireItem(userId, id);
        if (!isRecurring(item)) {
            itemDao.markDone(id, userId);
            return;
        }
        LocalDateTime occur = parseTime(occurTime);
        if (occur == null) {
            occur = currentOccurrence(item, LocalDate.now().atStartOfDay());
        }
        if (occur == null) {
            throw new BusinessException(GlobalErrorCode.FAIL, "循环已结束，没有待完成的实例");
        }
        occurrenceDao.upsert(id, userId, occur, TodoOccurrence.STATUS_DONE, LocalDateTime.now(), null);
        LocalDateTime next = nextOccurrence(item, occur.plusSeconds(1));
        if (next == null) {
            // 规则已无后续实例，整个循环结束
            itemDao.markDone(id, userId);
        }
    }

    public void uncompleteItem(Long userId, Long id, String occurTime) {
        TodoItem item = requireItem(userId, id);
        if (!isRecurring(item)) {
            itemDao.markUndone(id, userId);
            return;
        }
        LocalDateTime occur = parseTime(occurTime);
        if (occur == null) {
            occur = currentOccurrence(item, LocalDate.now().atStartOfDay());
        }
        if (occur != null) {
            occurrenceDao.removeOccurrence(id, userId, occur);
        }
        // 若此前因循环结束被标记完成，这里同时恢复为进行中
        itemDao.markUndone(id, userId);
    }

    /** 跳过某一次循环 */
    public void skipItem(Long userId, Long id, String occurTime) {
        TodoItem item = requireItem(userId, id);
        if (!isRecurring(item)) {
            throw new BusinessException(GlobalErrorCode.FAIL, "仅循环事项支持跳过");
        }
        LocalDateTime occur = parseTime(occurTime);
        if (occur == null) {
            occur = currentOccurrence(item, LocalDate.now().atStartOfDay());
        }
        if (occur == null) {
            throw new BusinessException(GlobalErrorCode.FAIL, "循环已结束，没有可跳过的实例");
        }
        occurrenceDao.upsert(id, userId, occur, TodoOccurrence.STATUS_SKIPPED, null, "跳过本次");
    }

    public void moveItem(Long userId, Long id, Long groupId) {
        requireItem(userId, id);
        if (groupId != null) {
            requireGroup(userId, groupId);
        }
        itemDao.moveGroup(id, userId, groupId);
    }

    public TodoItem detail(Long userId, Long id) {
        TodoItem item = requireItem(userId, id);
        Map<Long, TodoGroup> groups = groupDao.selectListByQuery(QueryWrapper.create()
                        .where(new QueryColumn("user_id").eq(userId)))
                .stream().collect(Collectors.toMap(TodoGroup::getId, g -> g, (a, b) -> a));
        decorateItem(item, groups, loadOccurrenceMap(userId, LocalDate.now().minusDays(31).atStartOfDay()),
                new HashMap<>(), LocalDateTime.now(), LocalDate.now().atStartOfDay());
        if (isRecurring(item)) {
            item.setDoneTimes(occurrenceDao.countDone(id, userId));
        } else {
            item.setDoneTimes(Integer.valueOf(1).equals(item.getStatus()) ? 1 : 0);
        }
        return item;
    }

    private TodoItem requireItem(Long userId, Long id) {
        TodoItem item = id == null ? null : itemDao.selectOneById(id);
        if (item == null || !userId.equals(item.getUserId())
                || !Integer.valueOf(1).equals(item.getSys005())) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND, "待办不存在");
        }
        return item;
    }

    // ==================== 日历 ====================

    /** 展开指间区间内的所有发生实例，供日历视图展示 */
    public List<TodoCalendarItem> calendar(Long userId, LocalDate start, LocalDate end) {
        LocalDate rangeStart = start == null ? LocalDate.now().withDayOfMonth(1) : start;
        LocalDate rangeEnd = end == null ? rangeStart.plusMonths(2) : end;
        if (rangeEnd.isBefore(rangeStart)) {
            LocalDate tmp = rangeStart;
            rangeStart = rangeEnd;
            rangeEnd = tmp;
        }
        if (rangeEnd.isAfter(rangeStart.plusMonths(3))) {
            rangeEnd = rangeStart.plusMonths(3);
        }
        LocalDateTime from = rangeStart.atStartOfDay();
        LocalDateTime to = rangeEnd.atTime(LocalTime.MAX);
        List<TodoItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId)));
        Map<Long, TodoGroup> groups = groupDao.selectListByQuery(QueryWrapper.create()
                        .where(new QueryColumn("user_id").eq(userId)))
                .stream().collect(Collectors.toMap(TodoGroup::getId, g -> g, (a, b) -> a));
        Map<String, TodoOccurrence> occurMap = loadOccurrenceMap(userId, from.minusDays(1));
        List<TodoCalendarItem> result = new ArrayList<>();
        for (TodoItem item : items) {
            if (Integer.valueOf(1).equals(item.getStatus())) {
                // 已完成的单次事项仍展示；已结束的循环系列不再展开
                if (!isRecurring(item) && item.getDueTime() != null
                        && !item.getDueTime().isBefore(from) && !item.getDueTime().isAfter(to)) {
                    result.add(buildCalendarItem(item, groups, item.getDueTime(), true, false));
                }
                continue;
            }
            if (!isRecurring(item)) {
                if (item.getDueTime() != null && !item.getDueTime().isBefore(from)
                        && !item.getDueTime().isAfter(to)) {
                    result.add(buildCalendarItem(item, groups, item.getDueTime(), false, false));
                }
                continue;
            }
            TodoRrule rule = TodoRrule.parse(item.getRrule());
            if (rule == null) {
                continue;
            }
            for (LocalDateTime occur : rule.expand(baseTime(item), from, to, 400)) {
                TodoOccurrence occurrence = occurMap.get(occurKey(item.getId(), occur));
                boolean done = occurrence != null
                        && Integer.valueOf(TodoOccurrence.STATUS_DONE).equals(occurrence.getStatus());
                boolean skipped = occurrence != null
                        && Integer.valueOf(TodoOccurrence.STATUS_SKIPPED).equals(occurrence.getStatus());
                result.add(buildCalendarItem(item, groups, occur, done, skipped));
            }
        }
        result.sort(Comparator.comparing(TodoCalendarItem::getOccurTime));
        return result;
    }

    private TodoCalendarItem buildCalendarItem(TodoItem item, Map<Long, TodoGroup> groups,
                                               LocalDateTime occur, boolean done, boolean skipped) {
        TodoCalendarItem vo = new TodoCalendarItem();
        vo.setItemId(item.getId());
        vo.setGroupId(item.getGroupId());
        vo.setTitle(item.getTitle());
        vo.setPriority(item.getPriority());
        vo.setOccurTime(occur);
        vo.setDone(done);
        vo.setSkipped(skipped);
        TodoGroup group = item.getGroupId() == null ? null : groups.get(item.getGroupId());
        if (group != null) {
            vo.setGroupName(group.getName());
        }
        String color = item.getColor() != null && !item.getColor().isBlank()
                ? item.getColor() : (group == null ? null : group.getColor());
        vo.setColor(color == null ? "#1677ff" : color);
        return vo;
    }

    // ==================== 统计 ====================

    /** 待办总览与近7日完成趋势 */
    public Map<String, Object> stats(Long userId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        List<TodoItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("user_id").eq(userId)));
        if (items.size() > 2000) {
            items = new ArrayList<>(items.subList(0, 2000));
        }
        List<TodoOccurrence> occurrences = occurrenceDao.selectSince(userId, today.minusDays(30).atStartOfDay());
        // 事项删除后其历史实例不应再计入统计
        Set<Long> itemIds = items.stream().map(TodoItem::getId).collect(Collectors.toSet());
        occurrences = occurrences.stream()
                .filter(item -> itemIds.contains(item.getItemId()))
                .collect(Collectors.toList());
        Map<Long, TodoGroup> groups = groupDao.selectListByQuery(QueryWrapper.create()
                        .where(new QueryColumn("user_id").eq(userId)))
                .stream().collect(Collectors.toMap(TodoGroup::getId, g -> g, (a, b) -> a));

        int active = 0;
        int completed = 0;
        int todayTodo = 0;
        int overdue = 0;
        int todayDone = 0;
        Map<String, Integer> trend = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            trend.put(today.minusDays(i).toString(), 0);
        }
        for (TodoOccurrence occurrence : occurrences) {
            if (Integer.valueOf(TodoOccurrence.STATUS_DONE).equals(occurrence.getStatus())
                    && occurrence.getFinishTime() != null) {
                String day = occurrence.getFinishTime().toLocalDate().toString();
                if (trend.containsKey(day)) {
                    trend.merge(day, 1, Integer::sum);
                }
                if (occurrence.getFinishTime().toLocalDate().equals(today)) {
                    todayDone++;
                }
            }
        }
        Map<Long, List<TodoOccurrence>> byItem = occurrences.stream()
                .collect(Collectors.groupingBy(TodoOccurrence::getItemId));
        for (TodoItem item : items) {
            boolean done = Integer.valueOf(1).equals(item.getStatus());
            if (done) {
                completed++;
                // 循环系列的结束不计入趋势，实际完成次数已按实例统计
                if (!isRecurring(item) && item.getFinishTime() != null) {
                    String day = item.getFinishTime().toLocalDate().toString();
                    if (trend.containsKey(day)) {
                        trend.merge(day, 1, Integer::sum);
                    }
                    if (item.getFinishTime().toLocalDate().equals(today)) {
                        todayDone++;
                    }
                }
            } else {
                active++;
                if (isRecurring(item)) {
                    LocalDateTime occur = currentOccurrence(item, todayStart, byItem.get(item.getId()));
                    if (occur != null
                            && !occurrenceDone(byItem.get(item.getId()), item.getId(), occur)) {
                        if (occur.toLocalDate().equals(today)) {
                            todayTodo++;
                        } else if (occur.isBefore(now)) {
                            overdue++;
                        }
                    }
                } else if (item.getDueTime() != null) {
                    if (item.getDueTime().toLocalDate().equals(today)) {
                        todayTodo++;
                    } else if (item.getDueTime().isBefore(now)) {
                        overdue++;
                    }
                }
            }
        }
        int totalToday = todayTodo + todayDone;
        int completionRate = totalToday == 0 ? 0 : (int) Math.round(todayDone * 100.0 / totalToday);

        List<Map<String, Object>> trendList = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : trend.entrySet()) {
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("date", entry.getKey());
            node.put("count", entry.getValue());
            trendList.add(node);
        }
        List<Map<String, Object>> groupStats = new ArrayList<>();
        for (TodoGroup group : groups.values()) {
            long total = items.stream().filter(i -> group.getId().equals(i.getGroupId())).count();
            long done = items.stream().filter(i -> group.getId().equals(i.getGroupId())
                    && Integer.valueOf(1).equals(i.getStatus())).count();
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("id", group.getId());
            node.put("name", group.getName());
            node.put("color", group.getColor());
            node.put("total", total);
            node.put("done", done);
            groupStats.add(node);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("active", active);
        result.put("completed", completed);
        result.put("todayTodo", todayTodo);
        result.put("todayDone", todayDone);
        result.put("overdue", overdue);
        result.put("completionRate", completionRate);
        result.put("weekTrend", trendList);
        result.put("groups", groupStats);
        return result;
    }

    // ==================== 提醒调度 ====================

    /**
     * 生成未来窗口内的提醒并触发到期提醒
     * 由定时任务每分钟调用一次
     */
    public void fireDueReminders() {
        LocalDateTime now = LocalDateTime.now();
        // 停机期间错过的提醒不补发，避免启动时集中轰炸；窗口与触发查询保持一致，避免僵尸记录
        LocalDateTime staleBefore = now.minusHours(6);
        reminderDao.invalidateStale(staleBefore);
        materializeReminders(now);
        List<TodoReminder> due = reminderDao.selectDue(now, staleBefore, REMINDER_FIRE_LIMIT);
        for (TodoReminder reminder : due) {
            try {
                fireOne(reminder);
            } catch (Exception e) {
                log.warn("待办提醒触发失败: reminderId={}, {}", reminder.getId(), e.getMessage());
            }
        }
    }

    private void materializeReminders(LocalDateTime now) {
        LocalDateTime from = now.minusMinutes(5);
        LocalDateTime to = now.plusHours(REMINDER_WINDOW_HOURS);
        List<TodoItem> items = itemDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("remind_enabled").eq(1))
                .and(new QueryColumn("status").eq(0)));
        if (items.size() > 2000) {
            items = new ArrayList<>(items.subList(0, 2000));
        }
        for (TodoItem item : items) {
            List<Integer> offsets = parseOffsets(item.getRemindOffsets());
            if (offsets.isEmpty()) {
                offsets = new ArrayList<>();
                offsets.add(0);
            }
            List<LocalDateTime> occurs = new ArrayList<>();
            if (isRecurring(item)) {
                TodoRrule rule = TodoRrule.parse(item.getRrule());
                if (rule == null) {
                    continue;
                }
                occurs.addAll(rule.expand(baseTime(item), from, to, 100));
            } else if (item.getDueTime() != null) {
                occurs.add(item.getDueTime());
            } else if (item.getRemindTime() != null) {
                occurs.add(item.getRemindTime());
                offsets = new ArrayList<>();
                offsets.add(0);
            }
            for (LocalDateTime occur : occurs) {
                for (Integer offset : offsets) {
                    LocalDateTime remindAt = occur.minusMinutes(offset == null ? 0 : offset);
                    if (remindAt.isBefore(from) || remindAt.isAfter(to)) {
                        continue;
                    }
                    reminderDao.insertIgnore(item.getId(), item.getUserId(), occur, offset, remindAt);
                }
            }
        }
    }

    private void fireOne(TodoReminder reminder) {
        TodoItem item = itemDao.selectOneById(reminder.getItemId());
        if (item == null || !Integer.valueOf(1).equals(item.getSys005())
                || !Integer.valueOf(0).equals(item.getStatus())) {
            reminderDao.markFired(reminder.getId(), null);
            return;
        }
        if (isRecurring(item)) {
            TodoOccurrence occurrence = occurrenceDao.selectOneByQuery(QueryWrapper.create()
                    .where(new QueryColumn("item_id").eq(item.getId()))
                    .and(new QueryColumn("occur_time").eq(reminder.getOccurTime()))
                    .and(new QueryColumn("sys005").eq(1))
                    .limit(1));
            if (occurrence != null) {
                // 本次已处理，无需提醒
                reminderDao.markFired(reminder.getId(), null);
                return;
            }
        }
        String when = reminder.getOccurTime() == null ? ""
                : reminder.getOccurTime().format(TIME_FORMAT);
        String title = "待办提醒：" + item.getTitle();
        String content;
        if (reminder.getOffsetMinutes() != null && reminder.getOffsetMinutes() > 0) {
            content = "「" + item.getTitle() + "」将在 " + reminder.getOffsetMinutes()
                    + " 分钟后到期（" + when + "）";
        } else {
            content = "「" + item.getTitle() + "」到期时间：" + when;
        }
        Long messageId = sendReminderMessage(item.getUserId(), title, content);
        reminderDao.markFired(reminder.getId(), messageId);
    }

    /**
     * 写入提醒类站内信(senderId=0 表示系统消息)
     */
    private Long sendReminderMessage(Long userId, String title, String content) {
        LocalDateTime now = LocalDateTime.now();
        SysMessage message = new SysMessage();
        message.setTitle(title);
        message.setContent(content);
        message.setMsgType(4);
        message.setSendType(1);
        message.setSenderId(0L);
        message.setSys001(now);
        message.setSys005(1);
        message.setSys006("todo");
        messageDao.insert(message);

        SysMessageReceiver receiver = new SysMessageReceiver();
        receiver.setMessageId(message.getId());
        receiver.setReceiverId(userId);
        receiver.setReadStatus(0);
        receiver.setHandleStatus(0);
        receiver.setSys001(now);
        receiver.setSys005(1);
        receiver.setSys006("todo");
        receiverDao.insert(receiver);
        return message.getId();
    }

    // ==================== 站内提醒 ====================

    public List<TodoNotification> listNotifications(Long userId, Boolean unreadOnly, Integer limit) {
        int size = limit == null || limit <= 0 ? 20 : Math.min(limit, 100);
        return notificationDao.selectNotifications(userId, Boolean.TRUE.equals(unreadOnly), size);
    }

    public int unreadCount(Long userId) {
        return notificationDao.countUnread(userId);
    }

    public void markNotificationRead(Long userId, Long id) {
        notificationDao.markRead(id, userId);
    }

    public void markAllNotificationsRead(Long userId) {
        notificationDao.markAllRead(userId);
    }

    // ==================== 内部工具 ====================

    private boolean isRecurring(TodoItem item) {
        return item.getRrule() != null && !item.getRrule().isBlank();
    }

    private LocalDateTime baseTime(TodoItem item) {
        return item.getDueTime() != null ? item.getDueTime() : item.getSys001();
    }

    private LocalDateTime nextOccurrence(TodoItem item, LocalDateTime after) {
        TodoRrule rule = TodoRrule.parse(item.getRrule());
        if (rule == null) {
            return null;
        }
        return rule.nextOccurrence(baseTime(item), after);
    }

    /** 取下一个未被跳过的循环实例，便于列表直接使用已加载的发生记录 */
    private LocalDateTime nextOccurrenceSkipping(TodoItem item, LocalDateTime reference,
                                                 Map<String, TodoOccurrence> occurMap) {
        LocalDateTime occur = nextOccurrence(item, reference);
        int guard = 0;
        while (occur != null && guard++ < 10) {
            TodoOccurrence record = occurMap.get(occurKey(item.getId(), occur));
            if (record != null
                    && Integer.valueOf(TodoOccurrence.STATUS_SKIPPED).equals(record.getStatus())) {
                occur = nextOccurrence(item, occur.plusSeconds(1));
                continue;
            }
            break;
        }
        return occur;
    }

    /** 取从 reference 开始最近一次未跳过的循环实例 */
    private LocalDateTime currentOccurrence(TodoItem item, LocalDateTime reference) {
        List<TodoOccurrence> occurrences = occurrenceDao.selectSince(item.getUserId(), reference);
        List<TodoOccurrence> mine = occurrences.stream()
                .filter(o -> item.getId().equals(o.getItemId()))
                .collect(Collectors.toList());
        return currentOccurrence(item, reference, mine);
    }

    private LocalDateTime currentOccurrence(TodoItem item, LocalDateTime reference,
                                            List<TodoOccurrence> occurrences) {
        if (!isRecurring(item)) {
            return item.getDueTime();
        }
        LocalDateTime occur = nextOccurrence(item, reference);
        if (occurrences != null) {
            Map<String, TodoOccurrence> map = occurrences.stream()
                    .filter(o -> item.getId().equals(o.getItemId()))
                    .collect(Collectors.toMap(o -> occurKey(o.getItemId(), o.getOccurTime()),
                            o -> o, (a, b) -> a));
            int guard = 0;
            while (occur != null && guard++ < 10) {
                TodoOccurrence record = map.get(occurKey(item.getId(), occur));
                if (record != null && Integer.valueOf(TodoOccurrence.STATUS_SKIPPED).equals(record.getStatus())) {
                    occur = nextOccurrence(item, occur.plusSeconds(1));
                    continue;
                }
                break;
            }
        }
        return occur;
    }

    private Map<String, TodoOccurrence> loadOccurrenceMap(Long userId, LocalDateTime since) {
        List<TodoOccurrence> list = occurrenceDao.selectSince(userId, since);
        Map<String, TodoOccurrence> map = new HashMap<>();
        for (TodoOccurrence occurrence : list) {
            map.put(occurKey(occurrence.getItemId(), occurrence.getOccurTime()), occurrence);
        }
        return map;
    }

    private String occurKey(Long itemId, LocalDateTime time) {
        return itemId + "|" + (time == null ? "" : time.format(TIME_FORMAT));
    }

    private boolean occurrenceDone(List<TodoOccurrence> occurrences, Long itemId, LocalDateTime occur) {
        if (occurrences == null || itemId == null || occur == null) {
            return false;
        }
        for (TodoOccurrence occurrence : occurrences) {
            if (itemId.equals(occurrence.getItemId()) && occur.equals(occurrence.getOccurTime())
                    && Integer.valueOf(TodoOccurrence.STATUS_DONE).equals(occurrence.getStatus())) {
                return true;
            }
        }
        return false;
    }

    private String normalizeRrule(String rrule) {
        if (rrule == null || rrule.isBlank()) {
            return "";
        }
        try {
            TodoRrule.parse(rrule);
            return rrule.trim().toUpperCase();
        } catch (IllegalArgumentException e) {
            throw new BusinessException(GlobalErrorCode.FAIL, e.getMessage());
        }
    }

    private List<Integer> parseOffsets(String offsets) {
        List<Integer> result = new ArrayList<>();
        if (offsets == null || offsets.isBlank()) {
            return result;
        }
        Set<Integer> unique = new LinkedHashSet<>();
        for (String token : offsets.split(",")) {
            if (token.isBlank()) {
                continue;
            }
            try {
                int value = Integer.parseInt(token.trim());
                if (value >= 0 && value <= MAX_OFFSET_MINUTES) {
                    unique.add(value);
                }
            } catch (NumberFormatException ignored) {
                // 忽略非法片段
            }
        }
        result.addAll(unique);
        result.sort(Integer::compareTo);
        return result;
    }

    private String joinOffsets(List<Integer> offsets) {
        if (offsets == null || offsets.isEmpty()) {
            return "";
        }
        return offsets.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private LocalDateTime parseTime(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String value = text.trim().replace('T', ' ');
        try {
            if (value.length() >= 19) {
                return LocalDateTime.parse(value.substring(0, 19), TIME_FORMAT);
            }
            if (value.length() == 10) {
                return LocalDate.parse(value).atStartOfDay();
            }
        } catch (Exception ignored) {
            // 交给调用方按空值处理
        }
        throw new BusinessException(GlobalErrorCode.FAIL, "时间格式不合法: " + text);
    }
}
