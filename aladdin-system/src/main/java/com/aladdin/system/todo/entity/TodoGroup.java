package com.aladdin.system.todo.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 个人待办-分组
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("todo_group")
public class TodoGroup extends BaseEntity {

    private Long userId;
    private String name;
    /** 分组颜色，前端预设色板 */
    private String color;
    private Integer sort;

    /** 分组下未完成数量 */
    @Column(ignore = true)
    private Integer todoCount;
    /** 分组下已完成数量 */
    @Column(ignore = true)
    private Integer doneCount;
}
