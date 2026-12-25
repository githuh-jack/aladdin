package com.aladdin.system.todo.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.todo.entity.TodoReminder;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 个人待办-提醒队列DAO
 *
 * @author cles
 * @date 2026/12/24
 */
public interface TodoReminderDao extends BaseDao<TodoReminder> {

    /** 幂等写入提醒，重复生成直接忽略 */
    @Insert("INSERT IGNORE INTO todo_reminder (item_id, user_id, occur_time, offset_minutes, " +
            "remind_time, fired, sys001, sys005, sys006) VALUES (#{itemId}, #{userId}, " +
            "#{occurTime}, #{offsetMinutes}, #{remindTime}, 0, NOW(), 1, 'todo')")
    int insertIgnore(@Param("itemId") Long itemId, @Param("userId") Long userId,
                     @Param("occurTime") LocalDateTime occurTime,
                     @Param("offsetMinutes") Integer offsetMinutes,
                     @Param("remindTime") LocalDateTime remindTime);

    /** 查询待触发的提醒 */
    @Select("SELECT * FROM todo_reminder WHERE fired = 0 AND remind_time <= #{now} " +
            "AND remind_time >= #{from} AND sys005 = 1 ORDER BY remind_time LIMIT #{limit}")
    List<TodoReminder> selectDue(@Param("now") LocalDateTime now,
                                 @Param("from") LocalDateTime from,
                                 @Param("limit") int limit);

    /** 标记提醒已触发 */
    @Update("UPDATE todo_reminder SET fired = 1, fired_time = NOW(), message_id = #{messageId}, " +
            "sys002 = NOW() WHERE id = #{id}")
    int markFired(@Param("id") Long id, @Param("messageId") Long messageId);

    /** 标记提醒失效(服务停机期间错过的过期提醒) */
    @Update("UPDATE todo_reminder SET fired = 2, sys002 = NOW() " +
            "WHERE fired = 0 AND remind_time < #{before}")
    int invalidateStale(@Param("before") LocalDateTime before);

    /** 事项变更后清理未触发的旧提醒 */
    @Update("DELETE FROM todo_reminder WHERE item_id = #{itemId} AND fired = 0")
    int deleteUnfiredByItem(@Param("itemId") Long itemId);
}
