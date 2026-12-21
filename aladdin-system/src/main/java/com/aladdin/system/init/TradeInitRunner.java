package com.aladdin.system.init;

import com.aladdin.common.security.config.SecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 网上交易初始化
 * 启动时自动建表、下发一级菜单/子菜单、管理员授权并写入演示数据
 *
 * @author cles
 * @date 2026/12/01
 */
@Component
@Order(value = 5)
public class TradeInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TradeInitRunner.class);

    private final JdbcTemplate jdbcTemplate;
    private final SecurityProperties securityProperties;

    public TradeInitRunner(JdbcTemplate jdbcTemplate, SecurityProperties securityProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.securityProperties = securityProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            initTables();
            initMenus();
            // 演示交易数据仅开发环境写入
            if (securityProperties.isDevMode()) {
                initDemoData();
            }
            log.info("网上交易初始化完成");
        } catch (Exception e) {
            log.warn("网上交易初始化异常: {}", e.getMessage());
        }
    }

    private void initTables() {
        for (String ddl : buildDdl()) {
            try {
                jdbcTemplate.execute(ddl);
            } catch (Exception e) {
                log.warn("建表失败: {}", e.getMessage());
            }
        }
    }

    private List<String> buildDdl() {
        List<String> list = new ArrayList<>();
        list.add("""
                CREATE TABLE IF NOT EXISTS `trade_category` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `name` varchar(100) DEFAULT '' COMMENT '分类名称',
                  `sort` int DEFAULT 0,
                  `status` int DEFAULT 1 COMMENT '1启用 0停用',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网上交易-商品分类'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `trade_goods` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `name` varchar(200) DEFAULT '' COMMENT '商品名称',
                  `category_id` bigint DEFAULT NULL COMMENT '分类ID',
                  `category_name` varchar(100) DEFAULT '' COMMENT '分类名称',
                  `cover` varchar(500) DEFAULT '' COMMENT '封面图',
                  `price` decimal(12,2) DEFAULT 0.00 COMMENT '售价(元)',
                  `stock` int DEFAULT 0 COMMENT '库存',
                  `sales` int DEFAULT 0 COMMENT '累计销量',
                  `status` int DEFAULT 1 COMMENT '1上架 0下架',
                  `description` varchar(1000) DEFAULT '' COMMENT '商品描述',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_category_id` (`category_id`),
                  KEY `idx_status` (`status`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网上交易-商品'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `trade_stock_log` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `goods_id` bigint DEFAULT NULL COMMENT '商品ID',
                  `goods_name` varchar(200) DEFAULT '' COMMENT '商品名称',
                  `change_type` varchar(20) DEFAULT '' COMMENT '补货/调整/下单扣减/取消回补/退款回补',
                  `change_qty` int DEFAULT 0 COMMENT '变动数量，正数入库负数出库',
                  `before_stock` int DEFAULT 0 COMMENT '变动前库存',
                  `after_stock` int DEFAULT 0 COMMENT '变动后库存',
                  `biz_no` varchar(64) DEFAULT '' COMMENT '关联单号',
                  `operator` varchar(50) DEFAULT '' COMMENT '操作人',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_goods_id` (`goods_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网上交易-库存流水'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `trade_customer` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `name` varchar(50) DEFAULT '' COMMENT '买家姓名',
                  `phone` varchar(20) DEFAULT '' COMMENT '联系电话',
                  `address` varchar(500) DEFAULT '' COMMENT '默认收货地址',
                  `order_count` int DEFAULT 0 COMMENT '已支付订单数',
                  `total_spent` decimal(14,2) DEFAULT 0.00 COMMENT '累计消费金额(元)',
                  `status` int DEFAULT 1 COMMENT '1正常 0停用',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_phone` (`phone`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网上交易-买家'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `trade_order` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_no` varchar(40) DEFAULT '' COMMENT '订单号',
                  `customer_id` bigint DEFAULT NULL COMMENT '买家ID',
                  `customer_name` varchar(50) DEFAULT '' COMMENT '买家姓名',
                  `phone` varchar(20) DEFAULT '' COMMENT '联系电话',
                  `address` varchar(500) DEFAULT '' COMMENT '收货地址',
                  `goods_id` bigint DEFAULT NULL COMMENT '商品ID',
                  `goods_name` varchar(200) DEFAULT '' COMMENT '商品名称',
                  `category_name` varchar(100) DEFAULT '' COMMENT '商品分类',
                  `price` decimal(12,2) DEFAULT 0.00 COMMENT '成交单价(元)',
                  `quantity` int DEFAULT 1 COMMENT '购买数量',
                  `total_amount` decimal(14,2) DEFAULT 0.00 COMMENT '订单金额(元)',
                  `pay_method` varchar(20) DEFAULT '' COMMENT '支付方式',
                  `status` int DEFAULT 0 COMMENT '0待支付 1待发货 2已发货 3已完成 4已取消 5已退款',
                  `express_company` varchar(50) DEFAULT '' COMMENT '快递公司',
                  `express_no` varchar(50) DEFAULT '' COMMENT '物流单号',
                  `remark` varchar(500) DEFAULT '',
                  `pay_time` datetime DEFAULT NULL,
                  `ship_time` datetime DEFAULT NULL,
                  `finish_time` datetime DEFAULT NULL,
                  `cancel_time` datetime DEFAULT NULL,
                  `refund_time` datetime DEFAULT NULL,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_no` (`order_no`),
                  KEY `idx_status` (`status`),
                  KEY `idx_customer_id` (`customer_id`),
                  KEY `idx_goods_id` (`goods_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网上交易-交易订单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `trade_flow` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_no` varchar(40) DEFAULT '' COMMENT '订单号',
                  `customer_name` varchar(50) DEFAULT '' COMMENT '买家姓名',
                  `flow_type` varchar(10) DEFAULT '' COMMENT '支付/退款',
                  `amount` decimal(14,2) DEFAULT 0.00 COMMENT '金额(元)，退款为负',
                  `pay_method` varchar(20) DEFAULT '' COMMENT '支付方式',
                  `operator` varchar(50) DEFAULT '' COMMENT '操作人',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_no` (`order_no`),
                  KEY `idx_flow_type` (`flow_type`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网上交易-资金流水'
                """);
        return list;
    }

    private void initMenus() {
        Long rootId = ensureRoot("/trade", "网上交易", 7, "lucide:store");
        List<String[]> menus = List.of(
                new String[]{"/trade/stat", "trade/stat/index", "交易概览", "lucide:gauge", "1"},
                new String[]{"/trade/goods", "trade/goods/index", "商品管理", "lucide:package", "2"},
                new String[]{"/trade/category", "trade/category/index", "商品分类", "lucide:tags", "3"},
                new String[]{"/trade/order", "trade/order/index", "交易订单", "lucide:shopping-cart", "4"},
                new String[]{"/trade/customer", "trade/customer/index", "买家管理", "lucide:users", "5"},
                new String[]{"/trade/flow", "trade/flow/index", "交易流水", "lucide:receipt-text", "6"});
        ensureChildren(rootId, menus, "trade:list");
    }

    private Long ensureRoot(String path, String name, int sort, String icon) {
        Long rootId = jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM sys_resource WHERE parent_id = 0 AND path = ?", Long.class, path);
        if (rootId == null) {
            jdbcTemplate.update("INSERT INTO sys_resource (resource_name, parent_id, sort, path, component, resource_type, perms, icon, status, sys001, sys003, sys005, sys006) " +
                            "VALUES (?, 0, ?, ?, NULL, 'M', '', ?, 1, NOW(), 1, 1, 'system')",
                    name, sort, path, icon);
            rootId = jdbcTemplate.queryForObject(
                    "SELECT MAX(id) FROM sys_resource WHERE parent_id = 0 AND path = ?", Long.class, path);
            log.info("初始化菜单根节点: {}({})", name, path);
        } else {
            jdbcTemplate.update("UPDATE sys_resource SET resource_name = ?, sort = ?, icon = ?, " +
                    "component = NULL, status = 1, sys005 = 1 WHERE id = ?", name, sort, icon, rootId);
        }
        grantAdminResource(rootId);
        return rootId;
    }

    private void ensureChildren(Long rootId, List<String[]> menus, String perms) {
        for (String[] m : menus) {
            Long menuId = jdbcTemplate.queryForObject(
                    "SELECT MAX(id) FROM sys_resource WHERE parent_id = ? AND path = ?",
                    Long.class, rootId, m[0]);
            if (menuId == null) {
                jdbcTemplate.update("INSERT INTO sys_resource (resource_name, parent_id, sort, path, component, resource_type, perms, icon, status, sys001, sys003, sys005, sys006) " +
                                "VALUES (?, ?, ?, ?, ?, 'M', ?, ?, 1, NOW(), 1, 1, 'system')",
                        m[2], rootId, Integer.parseInt(m[4]), m[0], m[1], perms, m[3]);
                menuId = jdbcTemplate.queryForObject(
                        "SELECT MAX(id) FROM sys_resource WHERE parent_id = ? AND path = ?",
                        Long.class, rootId, m[0]);
                log.info("初始化子菜单: {}", m[2]);
            } else {
                jdbcTemplate.update("UPDATE sys_resource SET resource_name = ?, sort = ?, component = ?, " +
                                "perms = ?, icon = ?, status = 1, sys005 = 1 WHERE id = ?",
                        m[2], Integer.parseInt(m[4]), m[1], perms, m[3], menuId);
            }
            grantAdminResource(menuId);
        }
    }

    private void grantAdminResource(Long resourceId) {
        if (resourceId == null) {
            return;
        }
        jdbcTemplate.update("INSERT INTO sys_role_resource (role_id, resource_id) " +
                        "SELECT 1, ? FROM DUAL WHERE NOT EXISTS " +
                        "(SELECT 1 FROM sys_role_resource WHERE role_id = 1 AND resource_id = ?)",
                resourceId, resourceId);
    }

    private void initDemoData() {
        if (count("trade_category") == 0) {
            jdbcTemplate.update("""
                    INSERT INTO trade_category (name, sort, status, remark, sys001, sys005) VALUES
                    ('数码电器', 1, 1, '', NOW(), 1),
                    ('服饰鞋包', 2, 1, '', NOW(), 1),
                    ('食品饮料', 3, 1, '', NOW(), 1)
                    """);
            log.info("初始化网上交易-商品分类演示数据");
        }
        if (count("trade_goods") == 0) {
            insertDemoGoods();
            log.info("初始化网上交易-商品演示数据");
        }
        if (count("trade_customer") == 0) {
            jdbcTemplate.update("""
                    INSERT INTO trade_customer (name, phone, address, order_count, total_spent, status, remark, sys001, sys005) VALUES
                    ('张伟', '13800001111', '上海市浦东新区世纪大道100号', 1, 299.00, 1, '', NOW(), 1),
                    ('李娜', '13900002222', '北京市朝阳区建国路88号', 1, 899.00, 1, '', NOW(), 1),
                    ('王强', '13700003333', '广州市天河区体育西路66号', 1, 178.00, 1, '', NOW(), 1)
                    """);
            log.info("初始化网上交易-买家演示数据");
        }
        if (count("trade_order") == 0) {
            insertDemoOrders();
            log.info("初始化网上交易-订单与流水演示数据");
        }
    }

    private void insertDemoGoods() {
        List<Object[]> goods = List.of(
                new Object[]{"无线蓝牙耳机", "数码电器", "降噪入耳式，续航30小时", new BigDecimal("299.00"), 48, 1, 1},
                new Object[]{"智能手表", "数码电器", "血氧心率监测，运动防水", new BigDecimal("899.00"), 19, 1, 1},
                new Object[]{"便携充电宝", "数码电器", "10000mAh 快充双向输出", new BigDecimal("129.00"), 60, 0, 1},
                new Object[]{"纯棉T恤", "服饰鞋包", "260g 重磅纯棉，多色可选", new BigDecimal("89.00"), 38, 2, 1},
                new Object[]{"运动鞋", "服饰鞋包", "轻量缓震，透气网面", new BigDecimal("459.00"), 25, 0, 1},
                new Object[]{"云南小粒咖啡", "食品饮料", "中度烘焙 500g 装", new BigDecimal("68.00"), 47, 3, 1});
        for (Object[] g : goods) {
            Long categoryId = jdbcTemplate.queryForObject(
                    "SELECT MAX(id) FROM trade_category WHERE name = ?", Long.class, g[1]);
            jdbcTemplate.update("INSERT INTO trade_goods (name, category_id, category_name, cover, price, stock, sales, status, description, remark, sys001, sys005) " +
                            "VALUES (?, ?, ?, '', ?, ?, ?, ?, ?, '', NOW(), 1)",
                    g[0], categoryId, g[1], g[3], g[4], g[5], g[6], g[2]);
        }
    }

    private void insertDemoOrders() {
        Long zhang = customerId("张伟");
        Long li = customerId("李娜");
        Long wang = customerId("王强");
        Long earphone = goodsByName("无线蓝牙耳机");
        Long watch = goodsByName("智能手表");
        Long tshirt = goodsByName("纯棉T恤");
        Long coffee = goodsByName("云南小粒咖啡");

        // 1. 已完成订单（6天前支付并发货）
        jdbcTemplate.update("""
                INSERT INTO trade_order (order_no, customer_id, customer_name, phone, address, goods_id, goods_name,
                    category_name, price, quantity, total_amount, pay_method, status, express_company, express_no, remark,
                    pay_time, ship_time, finish_time, sys001, sys005)
                VALUES (?, ?, '张伟', '13800001111', '上海市浦东新区世纪大道100号', ?, '无线蓝牙耳机',
                    '数码电器', 299.00, 1, 299.00, '微信支付', 3, '顺丰速运', 'SF1234567890', '',
                    DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 4 DAY),
                    DATE_SUB(NOW(), INTERVAL 6 DAY), 1)
                """, "DD" + daysAgoNo(6) + "001", zhang, earphone);
        // 2. 已发货订单（2天前支付）
        jdbcTemplate.update("""
                INSERT INTO trade_order (order_no, customer_id, customer_name, phone, address, goods_id, goods_name,
                    category_name, price, quantity, total_amount, pay_method, status, express_company, express_no, remark,
                    pay_time, ship_time, sys001, sys005)
                VALUES (?, ?, '李娜', '13900002222', '北京市朝阳区建国路88号', ?, '智能手表',
                    '数码电器', 899.00, 1, 899.00, '支付宝', 2, '京东物流', 'JD9876543210', '',
                    DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY),
                    DATE_SUB(NOW(), INTERVAL 2 DAY), 1)
                """, "DD" + daysAgoNo(2) + "002", li, watch);
        // 3. 待发货订单（今日支付）
        jdbcTemplate.update("""
                INSERT INTO trade_order (order_no, customer_id, customer_name, phone, address, goods_id, goods_name,
                    category_name, price, quantity, total_amount, pay_method, status, remark, pay_time, sys001, sys005)
                VALUES (?, ?, '王强', '13700003333', '广州市天河区体育西路66号', ?, '纯棉T恤',
                    '服饰鞋包', 89.00, 2, 178.00, '银行卡', 1, '', NOW(), NOW(), 1)
                """, "DD" + todayNo() + "003", wang, tshirt);
        // 4. 待支付订单
        jdbcTemplate.update("""
                INSERT INTO trade_order (order_no, customer_id, customer_name, phone, address, goods_id, goods_name,
                    category_name, price, quantity, total_amount, status, remark, sys001, sys005)
                VALUES (?, ?, '张伟', '13800001111', '上海市浦东新区世纪大道100号', ?, '云南小粒咖啡',
                    '食品饮料', 68.00, 3, 204.00, 0, '', NOW(), 1)
                """, "DD" + todayNo() + "004", zhang, coffee);

        // 支付流水：已完成/已发货/待发货三笔
        jdbcTemplate.update("""
                INSERT INTO trade_flow (order_no, customer_name, flow_type, amount, pay_method, operator, remark, sys001, sys005) VALUES
                (?, '张伟', '支付', 299.00, '微信支付', '系统', '订单支付', DATE_SUB(NOW(), INTERVAL 6 DAY), 1),
                (?, '李娜', '支付', 899.00, '支付宝', '系统', '订单支付', DATE_SUB(NOW(), INTERVAL 2 DAY), 1),
                (?, '王强', '支付', 178.00, '银行卡', '系统', '订单支付', NOW(), 1)
                """, "DD" + daysAgoNo(6) + "001", "DD" + daysAgoNo(2) + "002", "DD" + todayNo() + "003");
    }

    private Long customerId(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM trade_customer WHERE name = ?", Long.class, name);
    }

    private Long goodsByName(String name) {
        return jdbcTemplate.queryForObject(
                "SELECT MAX(id) FROM trade_goods WHERE name = ?", Long.class, name);
    }

    private String todayNo() {
        return java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")) + "10";
    }

    private String daysAgoNo(int days) {
        return java.time.LocalDate.now().minusDays(days)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd")) + "10";
    }

    private int count(String table) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }
}
