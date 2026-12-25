package com.aladdin.system.todo.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.todo.entity.TodoOccurrence;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 个人待办-循环发生记录DAO
 *
 * @author cles
 * @date 2026/12/24
 */
public interface TodoOccurrenceDao extends BaseDao<TodoOccurrence> {

    /**
     * 写入/覆盖某次循环的完成状态，重复触发时更新原记录
     */
    @Insert("INSERT INTO todo_occurrence (item_id, user_id, occur_time, status, finish_time, note, " +
            "sys001, sys005, sys006) VALUES (#{itemId}, #{userId}, #{occurTime}, #{status}, " +
            "#{finishTime}, #{note}, NOW(), 1, 'todo') " +
            "ON DUPLICATE KEY UPDATE status = #{status}, finish_time = #{finishTime}, " +
            "note = #{note}, sys005 = 1, sys002 = NOW()")
    int upsert(@Param("itemId") Long itemId, @Param("userId") Long userId,
               @Param("occurTime") LocalDateTime occurTime, @Param("status") Integer status,
               @Param("finishTime") LocalDateTime finishTime, @Param("note") String note);

    /** 撤销某次循环的完成/跳过记录 */
    @Update("UPDATE todo_occurrence SET sys005 = 0, sys002 = NOW() " +
            "WHERE item_id = #{itemId} AND user_id = #{userId} AND occur_time = #{occurTime}")
    int removeOccurrence(@Param("itemId") Long itemId, @Param("userId") Long userId,
                         @Param("occurTime") LocalDateTime occurTime);

    /** 查询用户在指定时间之后的发生记录 */
    @Select("SELECT * FROM todo_occurrence WHERE user_id = #{userId} AND sys005 = 1 " +
            "AND occur_time >= #{since} ORDER BY occur_time")
    List<TodoOccurrence> selectSince(@Param("userId") Long userId,
                                     @Param("since") LocalDateTime since);

    /** 统计某事项在时间区间内已完成次数 */
    @Select("SELECT COUNT(*) FROM todo_occurrence WHERE item_id = #{itemId} AND user_id = #{userId} " +
            "AND status = 1 AND sys005 = 1")
    int countDone(@Param("itemId") Long itemId, @Param("userId") Long userId);
}
