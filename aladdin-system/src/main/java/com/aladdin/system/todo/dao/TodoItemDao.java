package com.aladdin.system.todo.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.todo.entity.TodoItem;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 个人待办-事项DAO
 *
 * @author cles
 * @date 2026/12/24
 */
public interface TodoItemDao extends BaseDao<TodoItem> {

    /**
     * 全量更新可编辑字段（允许把到期时间、循环规则等清空）
     */
    @Update("UPDATE todo_item SET group_id = #{groupId}, title = #{title}, content = #{content}, " +
            "priority = #{priority}, color = #{color}, status = #{status}, due_time = #{dueTime}, " +
            "all_day = #{allDay}, rrule = #{rrule}, rrule_until = #{rruleUntil}, " +
            "remind_enabled = #{remindEnabled}, remind_offsets = #{remindOffsets}, " +
            "remind_time = #{remindTime}, sort = #{sort}, sys002 = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId} AND sys005 = 1")
    int updateEditable(TodoItem item);

    /** 标记单次事项完成 */
    @Update("UPDATE todo_item SET status = 1, finish_time = NOW(), sys002 = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId} AND sys005 = 1")
    int markDone(@Param("id") Long id, @Param("userId") Long userId);

    /** 取消单次事项完成 */
    @Update("UPDATE todo_item SET status = 0, finish_time = NULL, sys002 = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId} AND sys005 = 1")
    int markUndone(@Param("id") Long id, @Param("userId") Long userId);

    /** 移动分组(支持移动到未分组) */
    @Update("UPDATE todo_item SET group_id = #{groupId}, sys002 = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId} AND sys005 = 1")
    int moveGroup(@Param("id") Long id, @Param("userId") Long userId,
                  @Param("groupId") Long groupId);

    /** 分组删除后，组内事项回到未分组 */
    @Update("UPDATE todo_item SET group_id = NULL, sys002 = NOW() " +
            "WHERE group_id = #{groupId} AND user_id = #{userId} AND sys005 = 1")
    int clearGroup(@Param("groupId") Long groupId, @Param("userId") Long userId);
}
