package com.aladdin.system.todo.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 个人待办-日历项(展开后的循环实例)
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
public class TodoCalendarItem implements Serializable {

    private Long itemId;
    private Long groupId;
    private String groupName;
    private String title;
    private String color;
    private Integer priority;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime occurTime;

    private Boolean done;
    private Boolean skipped;
}
