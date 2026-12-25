package com.aladdin.system.init;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 统一收费中心初始化：pay_ 表结构与后台菜单
 * 收费中心为平台级模块，兼容培训系统业务(课时订单)，后续可扩展其他业务。
 *
 * @author cles
 * @date 2026/12/17
 */
@Component
@Order(value = 4)
public class PayInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PayInitRunner.class);

    private final JdbcTemplate jdbcTemplate;

    public PayInitRunner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            initTables();
            initMenus();
            log.info("收费中心数据初始化完成");
        } catch (Exception e) {
            log.warn("收费中心数据初始化异常: {}", e.getMessage());
        }
    }

    private void initTables() {
        for (String ddl : buildPayInitSql().split(";\n")) {
            String trimmed = ddl.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                jdbcTemplate.execute(trimmed);
            } catch (Exception e) {
                log.warn("创建收费中心表失败: {}", e.getMessage());
            }
        }
    }

    private void initMenus() {
        Long rootId = ensureMenuRoot("收费中心", "/app/pay", "lucide:wallet", 11);
        List<String[]> menus = List.of(
                new String[]{"/app/pay/order", "app/pay/order/index", "订单管理", "lucide:receipt-text", "1"},
                new String[]{"/app/pay/expense", "app/pay/expense/index", "支出管理", "lucide:hand-coins", "2"},
                new String[]{"/app/pay/report", "app/pay/report/index", "财务总览", "lucide:chart-pie", "3"},
                new String[]{"/app/pay/recon", "app/pay/recon/index", "退款对账", "lucide:scale", "6"},
                new String[]{"/app/pay/config", "app/pay/config/index", "支付配置", "lucide:settings-2", "4"},
                new String[]{"/app/pay/permission", "app/pay/permission/index", "收款权限", "lucide:shield-check", "5"});
        insertMenus(rootId, menus);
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

    private void insertMenus(Long rootId, List<String[]> menus) {
        if (rootId == null) {
            return;
        }
        for (String[] menu : menus) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM sys_resource WHERE path = ? AND parent_id = ?", Integer.class,
                    menu[0], rootId);
            if (count != null && count > 0) {
                continue;
            }
            jdbcTemplate.update("INSERT INTO sys_resource (resource_name, parent_id, sort, path, component, resource_type, perms, icon, status, sys001, sys003, sys005, sys006) " +
                            "VALUES (?, ?, ?, ?, ?, 'M', ?, ?, 1, NOW(), 1, 1, 'system')",
                    menu[2], rootId, Integer.parseInt(menu[4]), menu[0], menu[1], "", menu[3]);
            Long menuId = jdbcTemplate.queryForObject(
                    "SELECT id FROM sys_resource WHERE path = ? AND parent_id = ? ORDER BY id DESC LIMIT 1",
                    Long.class, menu[0], rootId);
            jdbcTemplate.update("INSERT IGNORE INTO sys_role_resource (role_id, resource_id) VALUES (1, ?)", menuId);
            log.info("初始化收费中心菜单: {}", menu[2]);
        }
    }

    /**
     * 收费中心建表语句(幂等)
     */
    public static String buildPayInitSql() {
        String audit = "  `sys001` datetime DEFAULT NULL,\n" +
                "  `sys002` datetime DEFAULT NULL,\n" +
                "  `sys003` bigint DEFAULT NULL,\n" +
                "  `sys004` bigint DEFAULT NULL,\n" +
                "  `sys005` int DEFAULT 1,\n" +
                "  `sys006` varchar(64) DEFAULT '',\n" +
                "  `sys007` varchar(64) DEFAULT '',\n";
        List<String> ddls = List.of(
                "CREATE TABLE IF NOT EXISTS `pay_order` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `order_no` varchar(32) NOT NULL COMMENT 'PAY+yyyyMMdd+6位流水',\n" +
                        "  `biz_type` varchar(30) DEFAULT 'other' COMMENT 'train_package课时 fee学杂费 other其他',\n" +
                        "  `biz_id` bigint DEFAULT NULL COMMENT '业务id(培训报名id)',\n" +
                        "  `user_id` bigint NOT NULL COMMENT '付款用户(tr_user.id)',\n" +
                        "  `user_domain` varchar(10) DEFAULT 'tr',\n  `user_name` varchar(50) DEFAULT '',\n" +
                        "  `source` int DEFAULT 1 COMMENT '1后台代录 2用户发起',\n" +
                        "  `pay_way` varchar(20) DEFAULT 'offline' COMMENT 'offline/user_code/afdian/wechat/alipay/other',\n" +
                        "  `pay_status` int DEFAULT 0 COMMENT '0待支付 1待确认 2已支付 3已退款 4已取消 5已过期',\n" +
                        "  `amount` decimal(10,2) DEFAULT 0.00 COMMENT '应收金额',\n" +
                        "  `paid_amount` decimal(10,2) DEFAULT 0.00 COMMENT '实收金额',\n" +
                        "  `refund_amount` decimal(10,2) DEFAULT 0.00 COMMENT '已退金额',\n" +
                        "  `pay_code` varchar(8) DEFAULT NULL COMMENT '当天唯一4位付款码',\n" +
                        "  `pay_code_date` date DEFAULT NULL,\n  `payer_remark` varchar(200) DEFAULT '',\n" +
                        "  `trade_no` varchar(64) DEFAULT '' COMMENT '第三方交易号',\n" +
                        "  `screenshot_file_id` bigint DEFAULT NULL COMMENT '支付截图文件',\n" +
                        "  `expire_time` datetime DEFAULT NULL,\n  `pay_time` datetime DEFAULT NULL,\n" +
                        "  `confirm_by` bigint DEFAULT NULL,\n  `confirm_name` varchar(50) DEFAULT '',\n" +
                        "  `refund_time` datetime DEFAULT NULL,\n  `title` varchar(100) DEFAULT '',\n" +
                        "  `remark` varchar(500) DEFAULT '',\n  `deliver_status` int DEFAULT 0 COMMENT '0未发放 1已发放',\n" +
                        audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_pay_order_no` (`order_no`),\n" +
                        "  UNIQUE KEY `uk_pay_code` (`pay_code_date`, `pay_code`),\n" +
                        "  KEY `idx_pay_order_user` (`user_id`),\n  KEY `idx_pay_order_status` (`pay_status`),\n" +
                        "  KEY `idx_pay_order_time` (`sys001`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='统一收费订单'",
                "CREATE TABLE IF NOT EXISTS `pay_order_item` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `order_id` bigint NOT NULL,\n  `item_name` varchar(100) DEFAULT '',\n" +
                        "  `item_type` varchar(20) DEFAULT 'fee' COMMENT 'lesson课时 fee费用 other其他',\n" +
                        "  `quantity` decimal(10,2) DEFAULT 1.00,\n  `unit_price` decimal(10,2) DEFAULT NULL,\n" +
                        "  `amount` decimal(10,2) DEFAULT 0.00,\n  `remark` varchar(200) DEFAULT '',\n" +
                        audit + "  PRIMARY KEY (`id`),\n  KEY `idx_pay_item_order` (`order_id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收费订单明细'",
                "CREATE TABLE IF NOT EXISTS `pay_payment` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `order_id` bigint NOT NULL,\n  `order_no` varchar(32) DEFAULT '',\n" +
                        "  `direction` int DEFAULT 1 COMMENT '1收款 2退款',\n  `amount` decimal(10,2) DEFAULT 0.00,\n" +
                        "  `pay_way` varchar(20) DEFAULT '',\n  `pay_account` varchar(100) DEFAULT '',\n" +
                        "  `trade_no` varchar(64) DEFAULT '',\n  `screenshot_file_id` bigint DEFAULT NULL,\n" +
                        "  `operator_id` bigint DEFAULT NULL,\n  `operator_name` varchar(50) DEFAULT '',\n" +
                        "  `status` int DEFAULT 1 COMMENT '1有效 0作废',\n  `remark` varchar(200) DEFAULT '',\n" +
                        "  `pay_time` datetime DEFAULT NULL,\n" + audit +
                        "  PRIMARY KEY (`id`),\n  KEY `idx_pay_payment_order` (`order_id`),\n" +
                        "  KEY `idx_pay_payment_time` (`pay_time`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收退款流水'",
                "CREATE TABLE IF NOT EXISTS `pay_expense` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `expense_no` varchar(32) NOT NULL,\n" +
                        "  `category` varchar(20) DEFAULT 'other' COMMENT 'rent/salary/teaching/office/marketing/equipment/other',\n" +
                        "  `amount` decimal(10,2) DEFAULT 0.00,\n  `expense_date` date DEFAULT NULL,\n" +
                        "  `payee` varchar(100) DEFAULT '',\n  `pay_way` varchar(20) DEFAULT '',\n" +
                        "  `voucher_file_id` bigint DEFAULT NULL,\n  `remark` varchar(200) DEFAULT '',\n" +
                        "  `operator_id` bigint DEFAULT NULL,\n  `operator_name` varchar(50) DEFAULT '',\n" +
                        "  `status` int DEFAULT 1 COMMENT '1有效 0作废',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_pay_expense_no` (`expense_no`),\n" +
                        "  KEY `idx_pay_expense_date` (`expense_date`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='财务支出'",
                "CREATE TABLE IF NOT EXISTS `pay_config` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `config_key` varchar(50) NOT NULL,\n  `config_value` varchar(1000) DEFAULT '',\n" +
                        "  `remark` varchar(200) DEFAULT '',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_pay_config_key` (`config_key`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付配置'",
                "CREATE TABLE IF NOT EXISTS `pay_permission` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `user_id` bigint NOT NULL,\n  `user_domain` varchar(10) DEFAULT 'tr',\n" +
                        "  `permission` varchar(40) NOT NULL,\n  `status` int DEFAULT 1,\n" +
                        "  `grant_by` bigint DEFAULT NULL,\n  `grant_name` varchar(50) DEFAULT '',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_pay_permission` (`user_id`, `permission`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收款单独授权'",
                "CREATE TABLE IF NOT EXISTS `pay_file` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `file_name` varchar(200) DEFAULT '',\n  `content_type` varchar(100) DEFAULT '',\n" +
                        "  `file_size` int DEFAULT 0,\n  `content` longblob,\n" +
                        "  `uploader_id` bigint DEFAULT NULL,\n  `uploader_domain` varchar(10) DEFAULT '',\n" +
                        "  `remark` varchar(200) DEFAULT '',\n" + audit +
                        "  PRIMARY KEY (`id`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='支付凭证文件'",
                "CREATE TABLE IF NOT EXISTS `pay_afdian_order` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `afdian_no` varchar(64) NOT NULL COMMENT '爱发电订单号',\n" +
                        "  `buyer_id` varchar(64) DEFAULT '',\n  `plan_title` varchar(200) DEFAULT '',\n" +
                        "  `remark` varchar(500) DEFAULT '',\n  `amount` decimal(10,2) DEFAULT 0.00,\n" +
                        "  `status` int DEFAULT NULL COMMENT '爱发电订单状态 2已支付',\n" +
                        "  `paid_time` datetime DEFAULT NULL,\n  `raw_json` mediumtext,\n" +
                        "  `match_status` int DEFAULT 0 COMMENT '0待匹配 1已匹配 2已忽略',\n" +
                        "  `order_id` bigint DEFAULT NULL COMMENT '匹配的收费订单',\n" + audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_pay_afdian_no` (`afdian_no`),\n" +
                        "  KEY `idx_pay_afdian_match` (`match_status`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='爱发电订单归档'",
                "CREATE TABLE IF NOT EXISTS `pay_refund` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `refund_no` varchar(32) NOT NULL COMMENT 'RF+yyyyMMdd+6位流水',\n" +
                        "  `payment_id` bigint DEFAULT NULL COMMENT '对应收退款流水 pay_payment.id',\n" +
                        "  `order_id` bigint DEFAULT NULL,\n  `order_no` varchar(32) DEFAULT '',\n" +
                        "  `user_id` bigint DEFAULT NULL,\n  `user_name` varchar(50) DEFAULT '',\n" +
                        "  `amount` decimal(10,2) DEFAULT 0.00,\n  `pay_way` varchar(20) DEFAULT '',\n" +
                        "  `channel_refund_no` varchar(64) DEFAULT '' COMMENT '渠道退款单号',\n" +
                        "  `channel_trade_no` varchar(64) DEFAULT '' COMMENT '渠道原支付交易号',\n" +
                        "  `channel_status` int DEFAULT 2 COMMENT '0待处理 1处理中 2已退款 3退款失败',\n" +
                        "  `confirm_status` int DEFAULT 1 COMMENT '0待确认 1已确认 2已作废',\n" +
                        "  `screenshot_file_id` bigint DEFAULT NULL,\n" +
                        "  `operator_id` bigint DEFAULT NULL,\n  `operator_name` varchar(50) DEFAULT '',\n" +
                        "  `refund_time` datetime DEFAULT NULL,\n  `remark` varchar(200) DEFAULT '',\n" +
                        audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_pay_refund_no` (`refund_no`),\n" +
                        "  KEY `idx_pay_refund_order` (`order_id`),\n  KEY `idx_pay_refund_payment` (`payment_id`),\n" +
                        "  KEY `idx_pay_refund_time` (`refund_time`),\n  KEY `idx_pay_refund_channel` (`channel_refund_no`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='退款单台账'",
                "CREATE TABLE IF NOT EXISTS `pay_recon_batch` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `batch_no` varchar(32) NOT NULL,\n" +
                        "  `period_start` date DEFAULT NULL,\n  `period_end` date DEFAULT NULL,\n" +
                        "  `pay_way` varchar(20) DEFAULT '' COMMENT '空=全部渠道',\n" +
                        "  `status` int DEFAULT 0 COMMENT '0开放 1已锁定 2已确认',\n" +
                        "  `internal_count` int DEFAULT 0,\n  `internal_amount` decimal(12,2) DEFAULT 0.00,\n" +
                        "  `channel_count` int DEFAULT 0,\n  `channel_amount` decimal(12,2) DEFAULT 0.00,\n" +
                        "  `matched_count` int DEFAULT 0,\n  `diff_count` int DEFAULT 0,\n" +
                        "  `pending_diff_count` int DEFAULT 0,\n" +
                        "  `create_by` bigint DEFAULT NULL,\n  `create_name` varchar(50) DEFAULT '',\n" +
                        "  `lock_by` bigint DEFAULT NULL,\n  `lock_name` varchar(50) DEFAULT '',\n" +
                        "  `lock_time` datetime DEFAULT NULL,\n" +
                        "  `confirm_by` bigint DEFAULT NULL,\n  `confirm_name` varchar(50) DEFAULT '',\n" +
                        "  `confirm_time` datetime DEFAULT NULL,\n  `remark` varchar(200) DEFAULT '',\n" +
                        audit +
                        "  PRIMARY KEY (`id`),\n  UNIQUE KEY `uk_pay_recon_batch_no` (`batch_no`),\n" +
                        "  KEY `idx_pay_recon_batch_period` (`period_start`, `period_end`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='退款对账批次'",
                "CREATE TABLE IF NOT EXISTS `pay_recon_channel` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `batch_id` bigint NOT NULL,\n" +
                        "  `channel_refund_no` varchar(64) DEFAULT '' COMMENT '渠道退款单号',\n" +
                        "  `order_no` varchar(32) DEFAULT '' COMMENT '渠道商户订单号',\n" +
                        "  `amount` decimal(10,2) DEFAULT 0.00,\n  `pay_way` varchar(20) DEFAULT '',\n" +
                        "  `status` int DEFAULT 2 COMMENT '渠道退款状态 2已退款',\n" +
                        "  `refund_time` datetime DEFAULT NULL,\n  `remark` varchar(200) DEFAULT '',\n" +
                        audit +
                        "  PRIMARY KEY (`id`),\n  KEY `idx_pay_recon_channel_batch` (`batch_id`),\n" +
                        "  KEY `idx_pay_recon_channel_no` (`channel_refund_no`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='渠道退款明细(对账导入)'",
                "CREATE TABLE IF NOT EXISTS `pay_recon_item` (\n  `id` bigint NOT NULL AUTO_INCREMENT,\n" +
                        "  `batch_id` bigint NOT NULL,\n" +
                        "  `diff_type` int DEFAULT 0 COMMENT '1内部有渠道无 2渠道有内部无 3金额不符',\n" +
                        "  `refund_id` bigint DEFAULT NULL,\n  `payment_id` bigint DEFAULT NULL,\n" +
                        "  `refund_no` varchar(32) DEFAULT '',\n  `channel_refund_no` varchar(64) DEFAULT '',\n" +
                        "  `order_no` varchar(32) DEFAULT '',\n  `pay_way` varchar(20) DEFAULT '',\n" +
                        "  `internal_amount` decimal(10,2) DEFAULT 0.00,\n" +
                        "  `channel_amount` decimal(10,2) DEFAULT 0.00,\n" +
                        "  `diff_amount` decimal(10,2) DEFAULT 0.00 COMMENT '内部金额-渠道金额',\n" +
                        "  `channel_status` int DEFAULT NULL,\n" +
                        "  `handle_status` int DEFAULT 0 COMMENT '0未处理 1已补记 2已忽略',\n" +
                        "  `handle_by` bigint DEFAULT NULL,\n  `handle_name` varchar(50) DEFAULT '',\n" +
                        "  `handle_time` datetime DEFAULT NULL,\n  `handle_remark` varchar(200) DEFAULT '',\n" +
                        "  `remark` varchar(200) DEFAULT '',\n" +
                        audit +
                        "  PRIMARY KEY (`id`),\n  KEY `idx_pay_recon_item_batch` (`batch_id`, `handle_status`),\n" +
                        "  KEY `idx_pay_recon_item_order` (`order_no`)\n" +
                        ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='退款对账差异明细'");
        return String.join(";\n", ddls);
    }
}
