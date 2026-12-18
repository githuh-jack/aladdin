package com.aladdin.system.init;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 教学域数据初始化：成绩子系统(gs_)/课外培训子系统(tr_)/公共消息(edu_message)
 * 两套用户体系相互独立，表结构与菜单均在此幂等创建
 *
 * @author cles
 * @date 2026/12/15
 */
@Component
@Order(value = 3)
public class EduInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EduInitRunner.class);

    private final JdbcTemplate jdbcTemplate;
    private final PasswordEncoder passwordEncoder;

    public EduInitRunner(JdbcTemplate jdbcTemplate, PasswordEncoder passwordEncoder) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            initTables();
            initMigrations();
            initMenus();
            initApps();
            initDemoData();
            log.info("教学域数据初始化完成");
        } catch (Exception e) {
            log.warn("教学域数据初始化异常: {}", e.getMessage());
        }
    }

    /** 存量库增量字段(新库由 CREATE TABLE 直接建好，此处容错执行) */
    private void initMigrations() {
        String[] sqls = new String[]{
                "ALTER TABLE gs_score ADD COLUMN score_status int DEFAULT 0 COMMENT '0正常 1缺考 2免考 3缓考'",
                "ALTER TABLE tr_course ADD COLUMN valid_days int DEFAULT 365 COMMENT '课包有效天数'",
                "ALTER TABLE tr_enroll MODIFY COLUMN status int DEFAULT 0 COMMENT '0待缴费 1在读 2停课 3已结课'"
        };
        for (String sql : sqls) {
            try {
                jdbcTemplate.execute(sql);
            } catch (Exception ignored) {
                // 字段已存在时忽略
            }
        }
    }

    private void initTables() {
        for (String ddl : buildEduInitSql().split(";\n")) {
            String trimmed = ddl.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                jdbcTemplate.execute(trimmed);
            } catch (Exception e) {
                log.warn("创建教学域表失败: {}", e.getMessage());
            }
        }
    }

    /** 菜单根节点 + 子菜单(按path+parent判重) */
    private void initMenus() {
        Long gsRoot = ensureMenuRoot("成绩系统", "/app/gs", "lucide:school", 10);
        Long trRoot = ensureMenuRoot("课外培训", "/app/tr", "lucide:graduation-cap", 11);

        List<String[]> gsMenus = List.of(
                new String[]{"/app/gs/class", "app/gs/class/index", "班级管理", "lucide:users-round", "1"},
                new String[]{"/app/gs/subject", "app/gs/subject/index", "科目管理", "lucide:book-open", "2"},
                new String[]{"/app/gs/exam", "app/gs/exam/index", "考试管理", "lucide:clipboard-list", "3"},
                new String[]{"/app/gs/score", "app/gs/score/index", "成绩录入", "lucide:pen-line", "4"},
                new String[]{"/app/gs/query", "app/gs/query/index", "成绩查询", "lucide:search", "5"},
                new String[]{"/app/gs/message", "app/gs/message/index", "消息通知", "lucide:message-square", "6"},
                new String[]{"/app/gs/user", "app/gs/user/index", "师生管理", "lucide:user-cog", "7"},
                new String[]{"/app/gs/analysis", "app/gs/analysis/index", "成绩分析", "lucide:chart-column", "8"},
                new String[]{"/app/gs/account", "app/edu/account/index", "账号设置", "lucide:user-round-cog", "9"});
        insertMenus(gsRoot, gsMenus, "gs:list");

        List<String[]> trMenus = List.of(
                new String[]{"/app/tr/course", "app/tr/course/index", "课程管理", "lucide:book-marked", "1"},
                new String[]{"/app/tr/class", "app/tr/class/index", "班级排课", "lucide:calendar-days", "2"},
                new String[]{"/app/tr/enroll", "app/tr/enroll/index", "报名收费", "lucide:user-round-plus", "3"},
                new String[]{"/app/tr/lesson", "app/tr/lesson/index", "课时消课", "lucide:timer", "4"},
                new String[]{"/app/tr/order", "app/tr/order/index", "收费订单", "lucide:receipt", "5"},
                new String[]{"/app/tr/my", "app/tr/my/index", "我的课时", "lucide:hourglass", "6"},
                new String[]{"/app/tr/pay", "app/pay/my/index", "我的付款", "lucide:wallet-cards", "7"},
                new String[]{"/app/tr/message", "app/tr/message/index", "消息通知", "lucide:message-square", "8"},
                new String[]{"/app/tr/user", "app/tr/user/index", "学员管理", "lucide:user-plus", "9"},
                new String[]{"/app/tr/report", "app/tr/report/index", "财务报表", "lucide:chart-pie", "10"},
                new String[]{"/app/tr/account", "app/edu/account/index", "账号设置", "lucide:user-round-cog", "11"});
        insertMenus(trRoot, trMenus, "tr:list");
    }

    private Long ensureMenuRoot(String name, String path, String icon, int sort) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_resource WHERE parent_id = 0 AND path = ?", Integer.class, path);
        if (count == null || count == 0) {
            jdbcTemplate.update("INSERT INTO sys_resource (resource_name, parent_id, sort, path, component, resource_type, perms, icon, status, sys001, sys003, sys005, sys006) " +
                    "VALUES (?, 0, ?, ?, NULL, 'M', '', ?, 1, NOW(), 1, 1, 'system')", name, sort, path, icon);
            log.info("初始化菜单根节点: {}({})", name, path);
        }
        Long rootId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_resource WHERE parent_id = 0 AND path = ? ORDER BY id LIMIT 1", Long.class, path);
        if (rootId != null) {
            jdbcTemplate.update("INSERT INTO sys_role_resource (role_id, resource_id) " +
                    "SELECT 1, ? FROM DUAL WHERE NOT EXISTS " +
                    "(SELECT 1 FROM sys_role_resource WHERE role_id = 1 AND resource_id = ?)", rootId, rootId);
        }
        return rootId;
    }

    private void insertMenus(Long rootId, List<String[]> menus, String perms) {
        if (rootId == null) {
            return;
        }
        for (String[] m : menus) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_resource WHERE path = ? AND parent_id = ?", Integer.class, m[0], rootId);
            if (count != null && count > 0) {
                continue;
            }
            jdbcTemplate.update("INSERT INTO sys_resource (resource_name, parent_id, sort, path, component, resource_type, perms, icon, status, sys001, sys003, sys005, sys006) " +
                            "VALUES (?, ?, ?, ?, ?, 'M', ?, ?, 1, NOW(), 1, 1, 'system')",
                    m[2], rootId, Integer.parseInt(m[4]), m[0], m[1], perms, m[3]);
            Long menuId = jdbcTemplate.queryForObject(
                    "SELECT id FROM sys_resource WHERE path = ? AND parent_id = ? ORDER BY id DESC LIMIT 1", Long.class, m[0], rootId);
            jdbcTemplate.update("INSERT IGNORE INTO sys_role_resource (role_id, resource_id) VALUES (1, ?)", menuId);
            log.info("初始化教学域子菜单: {}", m[2]);
        }
    }

    private void initApps() {
        Long gsRoot = queryMenuId("/app/gs");
        Long trRoot = queryMenuId("/app/tr");
        ensureApp("成绩系统", "gs", "学校成绩展示系统(老师录入、学生查询，独立用户体系)", gsRoot);
        ensureApp("课外培训", "tr", "课外培训系统(课程收费、课时消耗，独立用户体系)", trRoot);
    }

    private Long queryMenuId(String path) {
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM sys_resource WHERE parent_id = 0 AND path = ? ORDER BY id LIMIT 1", Long.class, path);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private void ensureApp(String name, String code, String desc, Long menuId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_app WHERE app_code = ?", Integer.class, code);
        if (count != null && count > 0) {
            return;
        }
        jdbcTemplate.update("INSERT INTO sys_app (app_name, app_code, description, allow_register, menu_id, init_sql, tables_initialized, status, sys001, sys003, sys005, sys006) " +
                        "VALUES (?, ?, ?, 0, ?, ?, 1, 1, NOW(), 1, 1, 'system')",
                name, code, desc, menuId, buildEduInitSql());
        log.info("初始化应用: {}({})", name, code);
    }

    /** 演示账号与基础字典：仅在用户表为空时播种 */
    private void initDemoData() {
        Integer gsCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM gs_user", Integer.class);
        if (gsCount == null || gsCount == 0) {
            String pwd = passwordEncoder.encode("123456");
            jdbcTemplate.update("INSERT INTO gs_class (name, grade_year, head_teacher_id, sort, status, sys001, sys003, sys005, sys006) " +
                    "VALUES ('高一(1)班', '2026级', NULL, 1, 1, NOW(), 1, 1, 'gs')");
            Long classId = jdbcTemplate.queryForObject("SELECT id FROM gs_class ORDER BY id LIMIT 1", Long.class);
            jdbcTemplate.update("INSERT INTO gs_user (username, password, real_name, role, class_id, phone, status, sys001, sys003, sys005, sys006) VALUES " +
                            "(?, ?, '系统管理员', 'admin', NULL, '', 1, NOW(), 1, 1, 'gs'), " +
                            "(?, ?, '张老师', 'teacher', NULL, '', 1, NOW(), 1, 1, 'gs'), " +
                            "(?, ?, '李明', 'student', ?, '', 1, NOW(), 1, 1, 'gs'), " +
                            "(?, ?, '王芳', 'student', ?, '', 1, NOW(), 1, 1, 'gs')",
                    "admin", pwd, "teacher01", pwd, "student01", pwd, classId, "student02", pwd, classId);
            Long teacherId = jdbcTemplate.queryForObject("SELECT id FROM gs_user WHERE username = 'teacher01'", Long.class);
            jdbcTemplate.update("UPDATE gs_class SET head_teacher_id = ? WHERE id = ?", teacherId, classId);
            jdbcTemplate.update("INSERT INTO gs_subject (name, code, full_score, sort, status, sys001, sys003, sys005, sys006) VALUES " +
                    "('语文', 'CHN', 150, 1, 1, NOW(), 1, 1, 'gs'), " +
                    "('数学', 'MAT', 150, 2, 1, NOW(), 1, 1, 'gs'), " +
                    "('英语', 'ENG', 150, 3, 1, NOW(), 1, 1, 'gs')");
            log.info("初始化成绩系统演示数据");
        }

        Integer trCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM tr_user", Integer.class);
        if (trCount == null || trCount == 0) {
            String pwd = passwordEncoder.encode("123456");
            jdbcTemplate.update("INSERT INTO tr_user (username, password, real_name, role, phone, status, sys001, sys003, sys005, sys006) VALUES " +
                            "(?, ?, '系统管理员', 'admin', '', 1, NOW(), 1, 1, 'tr'), " +
                            "(?, ?, '刘老师', 'teacher', '', 1, NOW(), 1, 1, 'tr'), " +
                            "(?, ?, '赵财务', 'finance', '', 1, NOW(), 1, 1, 'tr'), " +
                            "(?, ?, '陈一', 'student', '', 1, NOW(), 1, 1, 'tr'), " +
                            "(?, ?, '周可', 'student', '', 1, NOW(), 1, 1, 'tr')",
                    "admin", pwd, "teacher01", pwd, "finance01", pwd, "student01", pwd, "student02", pwd);
            jdbcTemplate.update("INSERT INTO tr_course (name, category, total_lessons, price, description, status, sys001, sys003, sys005, sys006) VALUES " +
                    "('少儿编程 Scratch', '科技', 24, 3600.00, '24课时，含结课作品展', 1, NOW(), 1, 1, 'tr'), " +
                    "('硬笔书法', '艺术', 16, 1600.00, '16课时，每周一次', 1, NOW(), 1, 1, 'tr')");
            Long courseId = jdbcTemplate.queryForObject("SELECT id FROM tr_course ORDER BY id LIMIT 1", Long.class);
            Long teacherId = jdbcTemplate.queryForObject("SELECT id FROM tr_user WHERE username = 'teacher01'", Long.class);
            jdbcTemplate.update("INSERT INTO tr_class (course_id, name, teacher_id, start_date, end_date, capacity, status, sys001, sys003, sys005, sys006) " +
                    "VALUES (?, 'Scratch 周六班', ?, CURDATE(), DATE_ADD(CURDATE(), INTERVAL 6 MONTH), 20, 1, NOW(), 1, 1, 'tr')",
                    courseId, teacherId);
            Long classId = jdbcTemplate.queryForObject("SELECT id FROM tr_class ORDER BY id LIMIT 1", Long.class);
            for (int i = 1; i <= 4; i++) {
                jdbcTemplate.update("INSERT INTO tr_schedule (class_id, lesson_no, start_time, end_time, room, teacher_id, status, sys001, sys003, sys005, sys006) " +
                                "VALUES (?, ?, DATE_ADD(NOW(), INTERVAL ? DAY), DATE_ADD(NOW(), INTERVAL ? DAY), 'A101', ?, 0, NOW(), 1, 1, 'tr')",
                        classId, i, i * 7, i * 7, teacherId);
            }
            log.info("初始化课外培训演示数据");
        }
    }

    /**
     * 教学域建表语句(亦写入 sys_app.init_sql)
     */
    public static String buildEduInitSql() {
        String audit = "  `sys001` datetime DEFAULT NULL,\n" +
                "  `sys002` datetime DEFAULT NULL,\n" +
                "  `sys003` bigint DEFAULT NULL,\n" +
                "  `sys004` bigint DEFAULT NULL,\n" +
                "  `sys005` int DEFAULT 1,\n" +
                "  `sys006` varchar(64) DEFAULT '',\n" +
                "  `sys007` varchar(64) DEFAULT '',\n";
        String tail = "  PRIMARY KEY (`id`)\n)";
        List<String> ddls = List.of(
                // ================= 成绩系统 =================
                "CREATE TABLE IF NOT EXISTS `gs_user` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `username` varchar(50) NOT NULL,\n  `password` varchar(100) NOT NULL,\n" +
                        "  `real_name` varchar(50) DEFAULT '',\n" +
                        "  `role` varchar(20) DEFAULT 'student' COMMENT 'admin/teacher/student',\n" +
                        "  `class_id` bigint DEFAULT NULL COMMENT '学生所属班级',\n" +
                        "  `phone` varchar(20) DEFAULT '',\n  `status` int DEFAULT 1,\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_gs_username` (`username`)\n" +
                        ") ENGINE=InnoDB AUTO_INCREMENT=500000 DEFAULT CHARSET=utf8mb4 COMMENT='成绩系统用户(独立用户体系)'",
                "CREATE TABLE IF NOT EXISTS `gs_class` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `name` varchar(50) NOT NULL,\n  `grade_year` varchar(20) DEFAULT '',\n" +
                        "  `head_teacher_id` bigint DEFAULT NULL,\n  `sort` int DEFAULT 0,\n  `status` int DEFAULT 1,\n" +
                        audit + tail + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩系统班级'",
                "CREATE TABLE IF NOT EXISTS `gs_class_teacher` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `class_id` bigint NOT NULL,\n  `teacher_id` bigint NOT NULL,\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_class_teacher` (`class_id`, `teacher_id`),\n" +
                        "  KEY `idx_class_teacher_teacher` (`teacher_id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩系统任课老师'",
                "CREATE TABLE IF NOT EXISTS `gs_subject` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `name` varchar(30) NOT NULL,\n  `code` varchar(20) DEFAULT '',\n" +
                        "  `full_score` decimal(6,1) DEFAULT 100.0,\n  `sort` int DEFAULT 0,\n  `status` int DEFAULT 1,\n" +
                        audit + tail + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩系统科目'",
                "CREATE TABLE IF NOT EXISTS `gs_exam` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `name` varchar(100) NOT NULL,\n  `term` varchar(20) DEFAULT '',\n" +
                        "  `class_id` bigint DEFAULT NULL,\n  `exam_date` date DEFAULT NULL,\n" +
                        "  `status` int DEFAULT 0 COMMENT '0草稿(未发布) 1已发布',\n" +
                        "  `publisher_id` bigint DEFAULT NULL,\n  `publish_time` datetime DEFAULT NULL,\n" +
                        audit + tail + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩系统考试'",
                "CREATE TABLE IF NOT EXISTS `gs_score` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `exam_id` bigint NOT NULL,\n  `subject_id` bigint NOT NULL,\n" +
                        "  `student_id` bigint NOT NULL,\n  `class_id` bigint DEFAULT NULL,\n" +
                        "  `score` decimal(6,1) DEFAULT NULL,\n  `remark` varchar(200) DEFAULT '',\n" +
                        "  `score_status` int DEFAULT 0 COMMENT '0正常 1缺考 2免考 3缓考',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_exam_subject_student` (`exam_id`, `subject_id`, `student_id`),\n" +
                        "  KEY `idx_student` (`student_id`)\n) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='成绩系统分数'",
                // ================= 课外培训 =================
                "CREATE TABLE IF NOT EXISTS `tr_user` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `username` varchar(50) NOT NULL,\n  `password` varchar(100) NOT NULL,\n" +
                        "  `real_name` varchar(50) DEFAULT '',\n" +
                        "  `role` varchar(20) DEFAULT 'student' COMMENT 'admin/teacher/finance/student',\n" +
                        "  `phone` varchar(20) DEFAULT '',\n  `status` int DEFAULT 1,\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_tr_username` (`username`)\n" +
                        ") ENGINE=InnoDB AUTO_INCREMENT=600000 DEFAULT CHARSET=utf8mb4 COMMENT='培训系统用户(独立用户体系)'",
                "CREATE TABLE IF NOT EXISTS `tr_course` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `name` varchar(100) NOT NULL,\n  `category` varchar(30) DEFAULT '',\n" +
                        "  `total_lessons` int DEFAULT 0 COMMENT '标准课时数',\n  `price` decimal(10,2) DEFAULT 0.00,\n" +
                        "  `description` varchar(500) DEFAULT '',\n  `status` int DEFAULT 1 COMMENT '1上架 0下架',\n" +
                        "  `valid_days` int DEFAULT 365 COMMENT '课包有效天数',\n" +
                        audit + tail + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训课程'",
                "CREATE TABLE IF NOT EXISTS `tr_class` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `course_id` bigint NOT NULL,\n  `name` varchar(100) DEFAULT '',\n  `teacher_id` bigint DEFAULT NULL,\n" +
                        "  `start_date` date DEFAULT NULL,\n  `end_date` date DEFAULT NULL,\n  `capacity` int DEFAULT 0,\n" +
                        "  `status` int DEFAULT 1 COMMENT '1开班 0停班',\n" +
                        audit + tail + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训班级'",
                "CREATE TABLE IF NOT EXISTS `tr_schedule` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `class_id` bigint NOT NULL,\n  `lesson_no` int DEFAULT 1,\n" +
                        "  `start_time` datetime DEFAULT NULL,\n  `end_time` datetime DEFAULT NULL,\n" +
                        "  `room` varchar(50) DEFAULT '',\n  `teacher_id` bigint DEFAULT NULL,\n" +
                        "  `status` int DEFAULT 0 COMMENT '0未上课 1已上课 2已取消',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_class_lesson` (`class_id`, `lesson_no`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训排课'",
                "CREATE TABLE IF NOT EXISTS `tr_order` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `order_no` varchar(32) NOT NULL,\n  `student_id` bigint NOT NULL,\n" +
                        "  `class_id` bigint DEFAULT NULL,\n  `course_id` bigint DEFAULT NULL,\n" +
                        "  `amount` decimal(10,2) DEFAULT 0.00,\n  `pay_status` int DEFAULT 0 COMMENT '0待支付 1已支付 2已退款',\n" +
                        "  `pay_type` varchar(20) DEFAULT '' COMMENT 'cash/wechat/alipay/transfer',\n  `pay_time` datetime DEFAULT NULL,\n" +
                        "  `refund_amount` decimal(10,2) DEFAULT 0.00,\n  `remark` varchar(200) DEFAULT '',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_order_no` (`order_no`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训收费订单'",
                "CREATE TABLE IF NOT EXISTS `tr_enroll` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `class_id` bigint NOT NULL,\n  `student_id` bigint NOT NULL,\n  `course_id` bigint DEFAULT NULL,\n" +
                        "  `order_id` bigint DEFAULT NULL,\n  `total_lessons` int DEFAULT 0,\n  `used_lessons` int DEFAULT 0,\n" +
                        "  `status` int DEFAULT 1 COMMENT '1在读 2停课 3已结课',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_class_student` (`class_id`, `student_id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训报名/课时账户'",
                "CREATE TABLE IF NOT EXISTS `tr_lesson_log` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `enroll_id` bigint NOT NULL,\n  `student_id` bigint NOT NULL,\n  `class_id` bigint DEFAULT NULL,\n" +
                        "  `lesson_id` bigint DEFAULT NULL COMMENT '消课对应排课id',\n" +
                        "  `change_type` int DEFAULT 1 COMMENT '1报名发放 2消课 3退费扣减 4赠送 5人工调整',\n" +
                        "  `delta` int DEFAULT 0 COMMENT '正数增加 负数减少',\n  `balance_after` int DEFAULT 0,\n" +
                        "  `request_no` varchar(64) NOT NULL COMMENT '幂等键',\n  `operator_id` bigint DEFAULT NULL,\n" +
                        "  `remark` varchar(200) DEFAULT '',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_request_no` (`request_no`),\n  KEY `idx_enroll` (`enroll_id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训课时流水'",
                "CREATE TABLE IF NOT EXISTS `tr_attendance` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `schedule_id` bigint NOT NULL,\n  `enroll_id` bigint NOT NULL,\n" +
                        "  `student_id` bigint NOT NULL,\n  `class_id` bigint DEFAULT NULL,\n" +
                        "  `status` int DEFAULT 1 COMMENT '1到课 2请假 3缺勤',\n  `remark` varchar(200) DEFAULT '',\n" +
                        audit + "  PRIMARY KEY (`id`),\n" +
                        "  UNIQUE KEY `uk_schedule_enroll` (`schedule_id`, `enroll_id`),\n" +
                        "  KEY `idx_attendance_student` (`student_id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训考勤'",
                "CREATE TABLE IF NOT EXISTS `tr_package` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `enroll_id` bigint NOT NULL,\n  `student_id` bigint NOT NULL,\n  `class_id` bigint NOT NULL,\n" +
                        "  `order_id` bigint NOT NULL,\n  `lessons` int DEFAULT 0 COMMENT '本次购买课时',\n" +
                        "  `refunded_lessons` int DEFAULT 0 COMMENT '已退课时',\n  `amount` decimal(10,2) DEFAULT 0.00,\n" +
                        "  `source` int DEFAULT 1 COMMENT '1首报 2续费 3赠送',\n" +
                        "  `expire_date` date DEFAULT NULL,\n  `remark` varchar(200) DEFAULT '',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_package_order` (`order_id`),\n  KEY `idx_package_enroll` (`enroll_id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='培训课包(购买批次，支持续费)'",
                // ================= 公共消息 =================
                "CREATE TABLE IF NOT EXISTS `edu_message` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `domain` varchar(10) NOT NULL COMMENT 'gs成绩/tr培训',\n  `sender_id` bigint DEFAULT NULL,\n" +
                        "  `sender_name` varchar(50) DEFAULT '',\n  `receiver_id` bigint DEFAULT 0 COMMENT '0=广播',\n" +
                        "  `receiver_role` varchar(20) DEFAULT '' COMMENT '广播到角色',\n  `class_id` bigint DEFAULT NULL COMMENT '广播到班级',\n" +
                        "  `msg_type` varchar(20) DEFAULT 'notice' COMMENT 'notice通知 leave留言 chat私信',\n" +
                        "  `title` varchar(100) DEFAULT '',\n  `content` varchar(1000) DEFAULT '',\n" +
                        "  `biz_type` varchar(20) DEFAULT '',\n  `biz_id` bigint DEFAULT NULL,\n  `status` int DEFAULT 1,\n" +
                        audit + tail + " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教学域消息通知'",
                "CREATE TABLE IF NOT EXISTS `edu_message_read` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `message_id` bigint NOT NULL,\n  `domain` varchar(10) DEFAULT '',\n  `user_id` bigint NOT NULL,\n" +
                        "  `read_time` datetime DEFAULT NULL,\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_message_user` (`message_id`, `user_id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教学域消息已读'",
                // ================= 公共审计 =================
                "CREATE TABLE IF NOT EXISTS `edu_audit_log` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `domain` varchar(10) NOT NULL COMMENT 'gs成绩/tr培训',\n" +
                        "  `operator_id` bigint DEFAULT NULL,\n  `operator_name` varchar(50) DEFAULT '',\n" +
                        "  `action` varchar(50) NOT NULL COMMENT '操作动作',\n  `biz_type` varchar(30) DEFAULT '',\n" +
                        "  `biz_id` bigint DEFAULT NULL,\n  `detail` varchar(500) DEFAULT '',\n" + audit + tail +
                        " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='教学域操作审计'");
        return String.join(";\n", ddls);
    }
}
