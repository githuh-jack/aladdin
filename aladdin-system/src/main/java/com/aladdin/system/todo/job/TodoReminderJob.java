package com.aladdin.system.todo.job;

import com.aladdin.system.todo.service.TodoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 个人待办提醒调度
 * 每分钟生成近期提醒并触发到期的站内信/桌面通知
 *
 * @author cles
 * @date 2026/12/24
 */
@Component
public class TodoReminderJob {

    private static final Logger log = LoggerFactory.getLogger(TodoReminderJob.class);

    private final TodoService todoService;

    public TodoReminderJob(TodoService todoService) {
        this.todoService = todoService;
    }

    @Scheduled(cron = "0 * * * * ?")
    public void remind() {
        try {
            todoService.fireDueReminders();
        } catch (Exception e) {
            log.warn("待办提醒任务执行失败: {}", e.getMessage());
        }
    }
}
