package com.aladdin.system.todo.init;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 个人待办初始化
 * 启动时自动建表、补齐菜单并授权给后台角色
 *
 * @author cles
 * @date 2026/12/24
 */
@Component
@Order(value = 4)
public class TodoInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TodoInitRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public TodoInitRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            initTables();
            initMenus();
            log.info("个人待办初始化完成");
        } catch (Exception e) {
            log.warn("个人待办初始化异常: {}", e.getMessage());
        }
    }

    private void initTables() {
        for (Map.Entry<String, String> entry : buildDdl().entrySet()) {
            try {
                jdbcTemplate.execute(entry.getValue());
            } catch (Exception e) {
                log.warn("建表失败: {} - {}", entry.getKey(), e.getMessage());
            }
        }
    }

    private Map<String, String> buildDdl() {
        Map<String, String> ddl = new LinkedHashMap<>();
        ddl.put("todo_group", """
                CREATE TABLE IF NOT EXISTS `todo_group` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `user_id` bigint NOT NULL COMMENT '所属用户',
                  `name` varchar(50) NOT NULL DEFAULT '' COMMENT '分组名称',
                  `color` varchar(20) DEFAULT '#1677ff' COMMENT '分组颜色',
                  `sort` int DEFAULT 0 COMMENT '排序',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_todo_group_user` (`user_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人待办分组'
                """);
        ddl.put("todo_item", """
                CREATE TABLE IF NOT EXISTS `todo_item` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `user_id` bigint NOT NULL COMMENT '所属用户',
                  `group_id` bigint DEFAULT NULL COMMENT '分组ID',
                  `title` varchar(200) NOT NULL DEFAULT '' COMMENT '标题',
                  `content` text COMMENT '备注内容',
                  `priority` int DEFAULT 0 COMMENT '0普通 1重要 2紧急',
                  `color` varchar(20) DEFAULT '' COMMENT '颜色标签，空则继承分组',
                  `status` int DEFAULT 0 COMMENT '0待办 1已完成',
                  `due_time` datetime DEFAULT NULL COMMENT '到期/开始时间',
                  `all_day` int DEFAULT 0 COMMENT '1全天事项',
                  `rrule` varchar(255) DEFAULT '' COMMENT 'iCalendar RRULE循环规则',
                  `rrule_until` datetime DEFAULT NULL COMMENT '循环结束时间',
                  `remind_enabled` int DEFAULT 0 COMMENT '1开启提醒',
                  `remind_offsets` varchar(100) DEFAULT '' COMMENT '提前提醒分钟数，逗号分隔',
                  `remind_time` datetime DEFAULT NULL COMMENT '无到期时间时的绝对提醒时间',
                  `finish_time` datetime DEFAULT NULL COMMENT '完成时间',
                  `sort` int DEFAULT 0 COMMENT '排序',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_todo_item_user` (`user_id`, `status`),
                  KEY `idx_todo_item_group` (`group_id`),
                  KEY `idx_todo_item_due` (`due_time`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人待办事项'
                """);
        ddl.put("todo_occurrence", """
                CREATE TABLE IF NOT EXISTS `todo_occurrence` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `item_id` bigint NOT NULL COMMENT '事项ID',
                  `user_id` bigint NOT NULL COMMENT '所属用户',
                  `occur_time` datetime NOT NULL COMMENT '本次发生时间',
                  `status` int DEFAULT 1 COMMENT '1已完成 2已跳过',
                  `finish_time` datetime DEFAULT NULL COMMENT '完成时间',
                  `note` varchar(200) DEFAULT '' COMMENT '备注',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  UNIQUE KEY `uk_todo_occurrence` (`item_id`, `occur_time`),
                  KEY `idx_todo_occurrence_user` (`user_id`, `occur_time`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人待办循环实例'
                """);
        ddl.put("todo_reminder", """
                CREATE TABLE IF NOT EXISTS `todo_reminder` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `item_id` bigint NOT NULL COMMENT '事项ID',
                  `user_id` bigint NOT NULL COMMENT '所属用户',
                  `occur_time` datetime NOT NULL COMMENT '本次发生时间',
                  `offset_minutes` int DEFAULT 0 COMMENT '提前分钟数',
                  `remind_time` datetime NOT NULL COMMENT '实际提醒时间',
                  `fired` int DEFAULT 0 COMMENT '0待触发 1已触发 2已失效',
                  `fired_time` datetime DEFAULT NULL COMMENT '触发时间',
                  `message_id` bigint DEFAULT NULL COMMENT '生成的站内信ID',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  UNIQUE KEY `uk_todo_reminder` (`item_id`, `occur_time`, `offset_minutes`),
                  KEY `idx_todo_reminder_fire` (`fired`, `remind_time`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='个人待办提醒队列'
                """);
        // 提醒通过站内信触达，补齐曾被清理的两张站内信表
        ddl.put("sys_message", """
                CREATE TABLE IF NOT EXISTS `sys_message` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `title` varchar(200) DEFAULT '' COMMENT '消息标题',
                  `content` text COMMENT '消息内容',
                  `msg_type` int DEFAULT 1 COMMENT '1系统通知 2私信 3待办 4提醒',
                  `send_type` int DEFAULT 1 COMMENT '1单发 2群发',
                  `sender_id` bigint DEFAULT 0 COMMENT '发送者，0为系统',
                  `tenant_id` bigint DEFAULT NULL,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_sys_message_type` (`msg_type`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内信'
                """);
        ddl.put("sys_message_receiver", """
                CREATE TABLE IF NOT EXISTS `sys_message_receiver` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `message_id` bigint NOT NULL COMMENT '消息ID',
                  `receiver_id` bigint NOT NULL COMMENT '接收者ID',
                  `read_status` int DEFAULT 0 COMMENT '0未读 1已读',
                  `read_time` datetime DEFAULT NULL COMMENT '阅读时间',
                  `handle_status` int DEFAULT 0 COMMENT '0未处理 1已处理 2已忽略',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_sys_message_receiver_user` (`receiver_id`, `read_status`),
                  KEY `idx_sys_message_receiver_msg` (`message_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内信接收记录'
                """);
        return ddl;
    }

    private void initMenus() {
        Long rootId = ensureRoot("/todo", "个人待办", 5, "lucide:list-todo");
        List<String[]> menus = List.of(
                new String[]{"/todo/list", "todo/index", "待办管理", "lucide:check-square", "1"},
                new String[]{"/todo/desktop", "todo/desktop", "桌面视图", "lucide:monitor", "2"});
        ensureChildren(rootId, menus, "todo:list");
    }

    private Long ensureRoot(String path, String name, int sort, String icon) {
        Long rootId = jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM sys_resource WHERE parent_id = 0 AND path = ?", Long.class, path);
        if (rootId == null) {
            jdbcTemplate.update("INSERT INTO sys_resource (resource_name, parent_id, sort, path, component, " +
                            "resource_type, perms, icon, status, sys001, sys003, sys005, sys006) " +
                            "VALUES (?, 0, ?, ?, NULL, 'M', '', ?, 1, NOW(), 1, 1, 'system')",
                    name, sort, path, icon);
            rootId = jdbcTemplate.queryForObject(
                    "SELECT MAX(id) FROM sys_resource WHERE parent_id = 0 AND path = ?", Long.class, path);
            log.info("初始化菜单根节点: {}({})", name, path);
        } else {
            jdbcTemplate.update("UPDATE sys_resource SET resource_name = ?, sort = ?, icon = ?, " +
                    "component = NULL, status = 1, sys005 = 1 WHERE id = ?", name, sort, icon, rootId);
        }
        grantRoles(rootId);
        return rootId;
    }

    private void ensureChildren(Long rootId, List<String[]> menus, String perms) {
        for (String[] menu : menus) {
            Long menuId = jdbcTemplate.queryForObject(
                    "SELECT MAX(id) FROM sys_resource WHERE parent_id = ? AND path = ?",
                    Long.class, rootId, menu[0]);
            if (menuId == null) {
                jdbcTemplate.update("INSERT INTO sys_resource (resource_name, parent_id, sort, path, component, " +
                                "resource_type, perms, icon, status, sys001, sys003, sys005, sys006) " +
                                "VALUES (?, ?, ?, ?, ?, 'M', ?, ?, 1, NOW(), 1, 1, 'system')",
                        menu[2], rootId, Integer.parseInt(menu[4]), menu[0], menu[1], perms, menu[3]);
                menuId = jdbcTemplate.queryForObject(
                        "SELECT MAX(id) FROM sys_resource WHERE parent_id = ? AND path = ?",
                        Long.class, rootId, menu[0]);
                log.info("初始化子菜单: {}", menu[2]);
            } else {
                jdbcTemplate.update("UPDATE sys_resource SET resource_name = ?, sort = ?, component = ?, " +
                                "perms = ?, icon = ?, status = 1, sys005 = 1 WHERE id = ?",
                        menu[2], Integer.parseInt(menu[4]), menu[1], perms, menu[3], menuId);
            }
            grantRoles(menuId);
        }
    }

    /** 个人待办对全部后台角色开放 */
    private void grantRoles(Long resourceId) {
        if (resourceId == null) {
            return;
        }
        jdbcTemplate.update("INSERT INTO sys_role_resource (role_id, resource_id) " +
                "SELECT r.id, ? FROM sys_role r WHERE r.role_key IN ('admin', 'user') " +
                "AND NOT EXISTS (SELECT 1 FROM sys_role_resource rr " +
                "WHERE rr.role_id = r.id AND rr.resource_id = ?)", resourceId, resourceId);
    }
}
