package com.aladdin.system.todo.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 个人待办-事项
 * status: 0待办 1已完成；priority: 0普通 1重要 2紧急
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("todo_item")
public class TodoItem extends BaseEntity {

    private Long userId;
    private Long groupId;
    private String title;
    private String content;
    private Integer priority;
    /** 事项颜色标签，为空时继承分组颜色 */
    private String color;
    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime dueTime;
    /** 1全天事项 */
    private Integer allDay;

    /** iCalendar RRULE 循环规则，为空表示单次事项 */
    private String rrule;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime rruleUntil;

    /** 1开启提醒 */
    private Integer remindEnabled;
    /** 相对到期时间的提醒偏移(分钟)，逗号分隔，如 0,15,60 */
    private String remindOffsets;
    /** 未设置到期时间时可单独指定的绝对提醒时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime remindTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishTime;
    private Integer sort;

    // ===== 展示字段(非数据库列) =====

    @Column(ignore = true)
    private String groupName;
    @Column(ignore = true)
    private String groupColor;

    /** 列表展示用的下一次(或当日)发生时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    @Column(ignore = true)
    private LocalDateTime nextOccurTime;
    /** 本次发生时间是否已完成 */
    @Column(ignore = true)
    private Boolean occurDone;
    /** 是否已逾期 */
    @Column(ignore = true)
    private Boolean overdue;
    /** 循环事项累计完成次数 */
    @Column(ignore = true)
    private Integer doneTimes;
}
