package com.aladdin.file.init;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 文件服务表结构初始化
 * 文件服务可独立部署，启动时确保 sys_file 元数据表存在
 *
 * @author cles
 * @date 2026/11/29
 */
@Component
public class FileTableInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FileTableInitRunner.class);

    private static final String SYS_FILE_DDL = """
            CREATE TABLE IF NOT EXISTS `sys_file` (
              `id` bigint NOT NULL AUTO_INCREMENT,
              `original_name` varchar(255) DEFAULT '' COMMENT '原始文件名',
              `file_name` varchar(255) DEFAULT '' COMMENT '存储文件名',
              `relative_path` varchar(500) NOT NULL COMMENT '相对路径(逻辑删除/物理清理依据)',
              `absolute_path` varchar(1000) DEFAULT '' COMMENT '访问地址',
              `file_size` bigint DEFAULT 0 COMMENT '文件大小(字节)',
              `extension` varchar(32) DEFAULT '' COMMENT '扩展名',
              `content_type` varchar(128) DEFAULT '' COMMENT 'MIME类型',
              `storage_type` varchar(20) DEFAULT 'local' COMMENT '存储类型 local/minio',
              `uploader_id` bigint DEFAULT NULL COMMENT '上传人ID',
              `uploader_name` varchar(64) DEFAULT '' COMMENT '上传人',
              `status` int DEFAULT 1 COMMENT '状态 1正常 0已逻辑删除 -1已物理清理',
              `sys001` datetime DEFAULT NULL,
              `sys002` datetime DEFAULT NULL,
              `sys003` bigint DEFAULT NULL,
              `sys004` bigint DEFAULT NULL,
              `sys005` int DEFAULT 1,
              `sys006` varchar(64) DEFAULT '',
              `sys007` varchar(64) DEFAULT '',
              PRIMARY KEY (`id`),
              KEY `idx_relative_path` (`relative_path`(191)),
              KEY `idx_uploader_id` (`uploader_id`)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文件元数据表(逻辑删除)'
            """;

    private final JdbcTemplate jdbcTemplate;

    public FileTableInitRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute(SYS_FILE_DDL);
        } catch (Exception e) {
            log.warn("初始化sys_file表失败: {}", e.getMessage());
        }
    }
}
