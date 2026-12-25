package com.aladdin.system.todo.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 个人待办-循环事项发生记录
 * status: 1已完成 2已跳过；单次事项不落此表
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("todo_occurrence")
public class TodoOccurrence extends BaseEntity {

    public static final int STATUS_DONE = 1;
    public static final int STATUS_SKIPPED = 2;

    private Long itemId;
    private Long userId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime occurTime;

    private Integer status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime finishTime;

    private String note;
}
