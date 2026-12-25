package com.aladdin.system.todo.dao;

import com.aladdin.system.todo.vo.TodoNotification;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 个人待办-提醒站内信DAO
 * 仅读写提醒类消息(msg_type = 4)，不复用带缓存计数的站内信服务，避免强依赖 Redis
 *
 * @author cles
 * @date 2026/12/24
 */
public interface TodoNotificationDao {

    @Select("<script>" +
            "SELECT r.id, r.message_id, r.read_status, r.sys001 AS create_time, " +
            "m.title, m.content, " +
            "(SELECT MAX(t.item_id) FROM todo_reminder t WHERE t.message_id = r.message_id) AS item_id " +
            "FROM sys_message_receiver r " +
            "LEFT JOIN sys_message m ON m.id = r.message_id " +
            "WHERE r.receiver_id = #{userId} AND r.sys005 = 1 AND m.msg_type = 4 " +
            "<if test='unreadOnly'>AND r.read_status = 0 </if>" +
            "ORDER BY r.id DESC LIMIT #{limit}" +
            "</script>")
    List<TodoNotification> selectNotifications(@Param("userId") Long userId,
                                               @Param("unreadOnly") boolean unreadOnly,
                                               @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM sys_message_receiver r " +
            "LEFT JOIN sys_message m ON m.id = r.message_id " +
            "WHERE r.receiver_id = #{userId} AND r.sys005 = 1 AND r.read_status = 0 " +
            "AND m.msg_type = 4")
    int countUnread(@Param("userId") Long userId);

    @Update("UPDATE sys_message_receiver SET read_status = 1, read_time = NOW(), sys002 = NOW() " +
            "WHERE id = #{id} AND receiver_id = #{userId} AND sys005 = 1")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    @Update("UPDATE sys_message_receiver SET read_status = 1, read_time = NOW(), sys002 = NOW() " +
            "WHERE receiver_id = #{userId} AND read_status = 0 AND sys005 = 1")
    int markAllRead(@Param("userId") Long userId);
}
