package com.aladdin.system.todo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 个人待办-站内提醒视图
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
public class TodoNotification implements Serializable {

    /** 站内信接收记录ID */
    private Long id;
    private Long messageId;
    /** 关联的待办事项ID，用于前端定位 */
    private Long itemId;
    private String title;
    private String content;
    private Integer readStatus;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime createTime;
}
