package com.aladdin.system.todo.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.system.todo.entity.TodoGroup;
import com.aladdin.system.todo.entity.TodoItem;
import com.aladdin.system.todo.service.TodoService;
import com.aladdin.system.todo.vo.TodoCalendarItem;
import com.aladdin.system.todo.vo.TodoNotification;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 个人待办
 * 分组、颜色标签、定时提醒、循环规则、日历与统计
 *
 * @author cles
 * @date 2026/12/24
 */
@RestController
@RequestMapping({"/todo", "/system/todo"})
public class TodoController {

    private final TodoService todoService;

    public TodoController(TodoService todoService) {
        this.todoService = todoService;
    }

    // ==================== 分组 ====================

    @GetMapping("/group/list")
    public R<List<TodoGroup>> groupList() {
        return R.ok(todoService.listGroups(currentUserId()));
    }

    @PostMapping("/group/save")
    public R<Long> groupSave(@RequestBody TodoGroup group) {
        return R.ok(todoService.saveGroup(currentUserId(), group));
    }

    @PostMapping("/group/remove/{id}")
    public R<Void> groupRemove(@PathVariable Long id) {
        todoService.removeGroup(currentUserId(), id);
        return R.ok();
    }

    @PostMapping("/group/reorder")
    public R<Void> groupReorder(@RequestBody ReorderRequest request) {
        todoService.reorderGroups(currentUserId(), request.getIds());
        return R.ok();
    }

    // ==================== 事项 ====================

    @GetMapping("/item/list")
    public R<List<TodoItem>> itemList(@RequestParam(required = false) Long groupId,
                                      @RequestParam(required = false) Integer status,
                                      @RequestParam(required = false) String keyword,
                                      @RequestParam(required = false) String view,
                                      @RequestParam(required = false) Boolean ungrouped) {
        return R.ok(todoService.listItems(currentUserId(), groupId, status, keyword, view, ungrouped));
    }

    @GetMapping("/item/detail/{id}")
    public R<TodoItem> itemDetail(@PathVariable Long id) {
        return R.ok(todoService.detail(currentUserId(), id));
    }

    @PostMapping("/item/save")
    public R<Long> itemSave(@RequestBody TodoItem item) {
        return R.ok(todoService.saveItem(currentUserId(), item));
    }

    @PostMapping("/item/remove/{id}")
    public R<Void> itemRemove(@PathVariable Long id) {
        todoService.removeItem(currentUserId(), id);
        return R.ok();
    }

    @PostMapping("/item/complete")
    public R<Void> itemComplete(@RequestBody ItemAction request) {
        todoService.completeItem(currentUserId(), request.getId(), request.getOccurTime());
        return R.ok();
    }

    @PostMapping("/item/uncomplete")
    public R<Void> itemUncomplete(@RequestBody ItemAction request) {
        todoService.uncompleteItem(currentUserId(), request.getId(), request.getOccurTime());
        return R.ok();
    }

    @PostMapping("/item/skip")
    public R<Void> itemSkip(@RequestBody ItemAction request) {
        todoService.skipItem(currentUserId(), request.getId(), request.getOccurTime());
        return R.ok();
    }

    @PostMapping("/item/move")
    public R<Void> itemMove(@RequestBody MoveRequest request) {
        todoService.moveItem(currentUserId(), request.getId(), request.getGroupId());
        return R.ok();
    }

    // ==================== 日历 / 统计 ====================

    @GetMapping("/calendar")
    public R<List<TodoCalendarItem>> calendar(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return R.ok(todoService.calendar(currentUserId(), start, end));
    }

    @GetMapping("/stats")
    public R<Map<String, Object>> stats() {
        return R.ok(todoService.stats(currentUserId()));
    }

    // ==================== 站内提醒 ====================

    @GetMapping("/notification/list")
    public R<List<TodoNotification>> notificationList(
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) Integer limit) {
        return R.ok(todoService.listNotifications(currentUserId(), unreadOnly, limit));
    }

    @GetMapping("/notification/unread")
    public R<Integer> notificationUnread() {
        return R.ok(todoService.unreadCount(currentUserId()));
    }

    @PostMapping("/notification/read/{id}")
    public R<Void> notificationRead(@PathVariable Long id) {
        todoService.markNotificationRead(currentUserId(), id);
        return R.ok();
    }

    @PostMapping("/notification/readAll")
    public R<Void> notificationReadAll() {
        todoService.markAllNotificationsRead(currentUserId());
        return R.ok();
    }

    /**
     * 当前登录用户；个人待办只面向后台系统用户
     */
    private Long currentUserId() {
        Long userId = LoginService.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(GlobalErrorCode.UNAUTHORIZED);
        }
        if ("biz".equals(LoginService.getCurrentUserType())) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN, "个人待办仅支持后台账号使用");
        }
        return userId;
    }

    @Data
    public static class ItemAction {
        private Long id;
        /** 循环事项的本次发生时间 yyyy-MM-dd HH:mm:ss */
        private String occurTime;
    }

    @Data
    public static class ReorderRequest {
        private List<Long> ids;
    }

    @Data
    public static class MoveRequest {
        private Long id;
        private Long groupId;
    }
}
