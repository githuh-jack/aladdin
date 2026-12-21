package com.aladdin.file.dao;

import com.aladdin.common.db.base.BaseDao;
import com.aladdin.file.entity.SysFile;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

/**
 * 文件元数据DAO
 *
 * @author cles
 * @date 2026/11/29
 */
public interface SysFileDao extends BaseDao<SysFile> {

    /** 逻辑删除：仅标记元数据，不删除服务器物理文件 */
    @Update("UPDATE sys_file SET status = 0, sys002 = NOW(), sys005 = 0 " +
            "WHERE relative_path = #{path} AND sys005 = 1")
    int logicalDeleteByPath(@Param("path") String path);

    /** 标记物理文件已被管理员清理 */
    @Update("UPDATE sys_file SET status = -1, sys002 = NOW() WHERE relative_path = #{path}")
    int markPurgedByPath(@Param("path") String path);
}
