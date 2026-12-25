package com.aladdin.system.todo.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.system.todo.entity.TodoGroup;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 个人待办-分组DAO
 *
 * @author cles
 * @date 2026/12/24
 */
public interface TodoGroupDao extends BaseDao<TodoGroup> {

    /** 调整分组排序 */
    @Update("UPDATE todo_group SET sort = #{sort}, sys002 = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId} AND sys005 = 1")
    int updateSort(@Param("id") Long id, @Param("userId") Long userId, @Param("sort") Integer sort);
}
