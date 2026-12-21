package com.aladdin.system.init;

import com.aladdin.common.security.config.SecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 积分兑换商城与物业管理初始化
 * 启动时自动建表、补齐一级菜单/子菜单、管理员授权并写入演示数据
 *
 * @author cles
 * @date 2026/11/30
 */
@Component
@Order(value = 4)
public class MallPropertyInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MallPropertyInitRunner.class);

    private final JdbcTemplate jdbcTemplate;
    private final SecurityProperties securityProperties;

    public MallPropertyInitRunner(JdbcTemplate jdbcTemplate, SecurityProperties securityProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.securityProperties = securityProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            initTables();
            migratePropertyColumns();
            initMallMenus();
            initPropertyMenus();
            // 演示数据仅开发环境写入，生产环境保持空库
            if (securityProperties.isDevMode()) {
                initMallDemoData();
                initPropertyDemoData();
            }
            log.info("积分兑换商城/物业管理初始化完成");
        } catch (Exception e) {
            log.warn("积分兑换商城/物业管理初始化异常: {}", e.getMessage());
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

    /** 既有物业表增补项目/业态字段，兼容小区与写字楼 */
    private void migratePropertyColumns() {
        ensureColumn("property_building", "project_id", "bigint DEFAULT NULL COMMENT '所属项目'");
        ensureColumn("property_building", "project_name", "varchar(100) DEFAULT '' COMMENT '所属项目名称'");
        ensureColumn("property_building", "building_type", "varchar(20) DEFAULT '住宅' COMMENT '住宅/写字楼/商业'");
        ensureColumn("property_room", "project_name", "varchar(100) DEFAULT '' COMMENT '所属项目名称'");
        ensureColumn("property_owner", "project_name", "varchar(100) DEFAULT '' COMMENT '所属项目名称'");
        ensureColumn("property_owner", "company", "varchar(200) DEFAULT '' COMMENT '企业名称'");
        ensureColumn("property_fee", "project_name", "varchar(100) DEFAULT '' COMMENT '所属项目名称'");
        ensureColumn("property_fee", "late_fee", "decimal(12,2) DEFAULT 0 COMMENT '滞纳金'");
        ensureColumn("property_fee", "refund_amount", "decimal(12,2) DEFAULT 0 COMMENT '退费金额'");
        ensureColumn("property_fee", "refund_time", "datetime DEFAULT NULL COMMENT '退费时间'");
        ensureColumn("property_fee", "refund_remark", "varchar(500) DEFAULT '' COMMENT '退费说明'");
        ensureColumn("mall_order", "refund_time", "datetime DEFAULT NULL COMMENT '退款时间'");
        ensureColumn("mall_order", "refund_remark", "varchar(500) DEFAULT '' COMMENT '退款原因'");
    }

    private void ensureColumn(String table, String column, String definition) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() " +
                        "AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                Integer.class, table, column);
        if (count == null || count == 0) {
            jdbcTemplate.execute("ALTER TABLE `" + table + "` ADD COLUMN `" + column + "` " + definition);
            log.info("补充字段: {}.{}", table, column);
        }
    }

    private List<String> buildDdl() {
        List<String> list = new ArrayList<>();
        // ==================== 积分兑换商城 ====================
        list.add("""
                CREATE TABLE IF NOT EXISTS `mall_category` (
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分商城-商品分类'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `mall_goods` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `name` varchar(200) DEFAULT '',
                  `category_id` bigint DEFAULT NULL,
                  `category_name` varchar(100) DEFAULT '',
                  `cover` varchar(500) DEFAULT '',
                  `points` int DEFAULT 0 COMMENT '所需积分',
                  `original_price` decimal(12,2) DEFAULT 0,
                  `stock` int DEFAULT 0,
                  `exchanged` int DEFAULT 0 COMMENT '已兑换数量',
                  `status` int DEFAULT 1 COMMENT '1上架 0下架',
                  `sort` int DEFAULT 0,
                  `description` varchar(1000) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_category` (`category_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分商城-商品'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `mall_member` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `member_no` varchar(32) DEFAULT '' COMMENT '会员编号',
                  `name` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `points` int DEFAULT 0 COMMENT '当前可用积分',
                  `total_points` int DEFAULT 0 COMMENT '累计获得积分',
                  `used_points` int DEFAULT 0 COMMENT '累计使用积分',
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
                  KEY `idx_member_no` (`member_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分商城-会员积分账户'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `mall_order` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_no` varchar(32) DEFAULT '' COMMENT '订单号',
                  `member_id` bigint DEFAULT NULL,
                  `member_name` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `goods_id` bigint DEFAULT NULL,
                  `goods_name` varchar(200) DEFAULT '',
                  `category_name` varchar(100) DEFAULT '',
                  `points` int DEFAULT 0 COMMENT '单品所需积分',
                  `quantity` int DEFAULT 1,
                  `total_points` int DEFAULT 0 COMMENT '合计积分',
                  `status` int DEFAULT 0 COMMENT '0待发货 1已发货 2已完成 3已取消 4已退款',
                  `receiver` varchar(50) DEFAULT '',
                  `address` varchar(300) DEFAULT '',
                  `express_company` varchar(50) DEFAULT '',
                  `express_no` varchar(50) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `ship_time` datetime DEFAULT NULL,
                  `finish_time` datetime DEFAULT NULL,
                  `cancel_time` datetime DEFAULT NULL,
                  `refund_time` datetime DEFAULT NULL COMMENT '退款时间',
                  `refund_remark` varchar(500) DEFAULT '' COMMENT '退款原因',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_no` (`order_no`),
                  KEY `idx_member_id` (`member_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分商城-兑换订单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `mall_points_log` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `member_id` bigint DEFAULT NULL,
                  `member_name` varchar(50) DEFAULT '',
                  `change_points` int DEFAULT 0 COMMENT '变动积分，正增负减',
                  `before_points` int DEFAULT 0,
                  `after_points` int DEFAULT 0,
                  `biz_type` varchar(20) DEFAULT '' COMMENT '兑换/调整/取消返还',
                  `biz_no` varchar(32) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `operator` varchar(50) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_member_id` (`member_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分商城-积分流水'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `mall_member_address` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `member_id` bigint DEFAULT NULL,
                  `member_name` varchar(50) DEFAULT '',
                  `contact_name` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `province` varchar(50) DEFAULT '',
                  `city` varchar(50) DEFAULT '',
                  `district` varchar(50) DEFAULT '',
                  `detail_address` varchar(300) DEFAULT '',
                  `postal_code` varchar(20) DEFAULT '',
                  `is_default` int DEFAULT 0 COMMENT '1默认地址 0普通地址',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_address_member` (`member_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='积分商城-会员地址'
                """);

        // ==================== 物业管理 ====================
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_project` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `code` varchar(32) DEFAULT '' COMMENT '项目编码',
                  `name` varchar(100) DEFAULT '',
                  `project_type` varchar(20) DEFAULT '住宅小区' COMMENT '住宅小区/写字楼/商业园区',
                  `address` varchar(300) DEFAULT '',
                  `manager` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `area` decimal(12,2) DEFAULT 0 COMMENT '建筑面积',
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-项目'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_building` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `project_id` bigint DEFAULT NULL COMMENT '所属项目',
                  `project_name` varchar(100) DEFAULT '',
                  `building_type` varchar(20) DEFAULT '住宅' COMMENT '住宅/写字楼/商业',
                  `code` varchar(32) DEFAULT '' COMMENT '楼栋编码',
                  `name` varchar(100) DEFAULT '',
                  `address` varchar(300) DEFAULT '',
                  `floors` int DEFAULT 0 COMMENT '楼层数',
                  `units` int DEFAULT 0 COMMENT '单元数',
                  `manager` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-楼栋'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_room` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `building_id` bigint DEFAULT NULL,
                  `building_name` varchar(100) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `floor` int DEFAULT 0,
                  `area` decimal(10,2) DEFAULT 0,
                  `room_type` varchar(20) DEFAULT '住宅' COMMENT '住宅/商铺/车位',
                  `status` int DEFAULT 1 COMMENT '1空置 2已入住 3维修中',
                  `owner_id` bigint DEFAULT NULL,
                  `owner_name` varchar(50) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_building_id` (`building_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-房屋'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_owner` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `name` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `id_card` varchar(32) DEFAULT '',
                  `building_id` bigint DEFAULT NULL,
                  `building_name` varchar(100) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `owner_type` varchar(20) DEFAULT '业主' COMMENT '业主/租户',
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-业主档案'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_repair` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `repair_no` varchar(32) DEFAULT '' COMMENT '报修单号',
                  `owner_id` bigint DEFAULT NULL,
                  `owner_name` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `building_name` varchar(100) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `repair_type` varchar(20) DEFAULT '其他' COMMENT '水电/门窗/电梯/公共设施/其他',
                  `title` varchar(200) DEFAULT '',
                  `content` varchar(1000) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0待派单 1处理中 2已完成 3已取消',
                  `handler` varchar(50) DEFAULT '' COMMENT '维修人员',
                  `handle_time` datetime DEFAULT NULL,
                  `finish_time` datetime DEFAULT NULL,
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_repair_no` (`repair_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-报修工单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_fee` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `bill_no` varchar(32) DEFAULT '' COMMENT '账单号',
                  `owner_id` bigint DEFAULT NULL,
                  `owner_name` varchar(50) DEFAULT '',
                  `building_name` varchar(100) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `fee_type` varchar(20) DEFAULT '物业费' COMMENT '物业费/水费/电费/停车费/其他',
                  `amount` decimal(12,2) DEFAULT 0,
                  `period` varchar(20) DEFAULT '' COMMENT '账期 yyyy-MM',
                  `status` int DEFAULT 0 COMMENT '0待缴费 1已缴费 2已逾期 3已退费',
                  `pay_time` datetime DEFAULT NULL,
                  `pay_method` varchar(20) DEFAULT '',
                  `late_fee` decimal(12,2) DEFAULT 0 COMMENT '滞纳金',
                  `refund_amount` decimal(12,2) DEFAULT 0 COMMENT '退费金额',
                  `refund_time` datetime DEFAULT NULL COMMENT '退费时间',
                  `refund_remark` varchar(500) DEFAULT '' COMMENT '退费说明',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_bill_no` (`bill_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-费用账单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_complaint` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `complaint_no` varchar(32) DEFAULT '' COMMENT '投诉单号',
                  `owner_id` bigint DEFAULT NULL,
                  `owner_name` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `building_name` varchar(100) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `type` varchar(20) DEFAULT '投诉' COMMENT '投诉/建议/咨询',
                  `title` varchar(200) DEFAULT '',
                  `content` varchar(1000) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0待处理 1处理中 2已处理',
                  `handler` varchar(50) DEFAULT '',
                  `reply` varchar(1000) DEFAULT '',
                  `handle_time` datetime DEFAULT NULL,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_complaint_no` (`complaint_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-投诉建议'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_visitor` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `visitor_name` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `reason` varchar(200) DEFAULT '',
                  `host_name` varchar(50) DEFAULT '',
                  `host_phone` varchar(20) DEFAULT '',
                  `building_name` varchar(100) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0在访 1已离开',
                  `visit_time` datetime DEFAULT NULL,
                  `leave_time` datetime DEFAULT NULL,
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_visitor_name` (`visitor_name`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-访客登记'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_parking_record` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `plate_no` varchar(20) DEFAULT '' COMMENT '车牌号',
                  `vehicle_type` varchar(20) DEFAULT '临时' COMMENT '临时/月租/年租',
                  `owner_name` varchar(50) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `parking_space` varchar(32) DEFAULT '',
                  `entry_time` datetime DEFAULT NULL,
                  `exit_time` datetime DEFAULT NULL,
                  `duration_minutes` int DEFAULT 0,
                  `amount` decimal(10,2) DEFAULT 0,
                  `status` int DEFAULT 0 COMMENT '0在场 1已离场',
                  `pay_status` int DEFAULT 0 COMMENT '0未缴费 1已缴费',
                  `pay_time` datetime DEFAULT NULL,
                  `pay_method` varchar(20) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_parking_plate` (`plate_no`),
                  KEY `idx_parking_entry` (`entry_time`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-车辆进出'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_parking_fee` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `fee_no` varchar(32) DEFAULT '' COMMENT '停车费单号',
                  `plate_no` varchar(20) DEFAULT '',
                  `owner_name` varchar(50) DEFAULT '',
                  `room_no` varchar(32) DEFAULT '',
                  `parking_space` varchar(32) DEFAULT '',
                  `fee_type` varchar(20) DEFAULT '月租' COMMENT '月租/年租/临时',
                  `amount` decimal(10,2) DEFAULT 0,
                  `start_date` date DEFAULT NULL,
                  `end_date` date DEFAULT NULL,
                  `status` int DEFAULT 0 COMMENT '0待缴费 1已缴费 2已过期',
                  `pay_time` datetime DEFAULT NULL,
                  `pay_method` varchar(20) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_parking_fee_no` (`fee_no`),
                  KEY `idx_parking_fee_plate` (`plate_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-停车费用'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `property_access_record` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `person_name` varchar(50) DEFAULT '',
                  `person_type` varchar(20) DEFAULT '业主' COMMENT '业主/租户/访客/员工',
                  `room_no` varchar(32) DEFAULT '',
                  `device_name` varchar(100) DEFAULT '',
                  `direction` varchar(10) DEFAULT '进入' COMMENT '进入/离开',
                  `access_time` datetime DEFAULT NULL,
                  `method` varchar(20) DEFAULT '人脸' COMMENT '刷卡/人脸/密码/访客码',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_access_time` (`access_time`),
                  KEY `idx_access_person` (`person_name`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物业-门禁进出'
                """);
        return list;
    }

    private void initMallMenus() {
        Long rootId = ensureRoot("/mall", "积分兑换商城", 5, "lucide:shopping-bag");
        List<String[]> menus = List.of(
                new String[]{"/mall/stat", "mall/stat/index", "商城概览", "lucide:gauge", "1"},
                new String[]{"/mall/goods", "mall/goods/index", "商品管理", "lucide:gift", "2"},
                new String[]{"/mall/category", "mall/category/index", "商品分类", "lucide:tags", "3"},
                new String[]{"/mall/order", "mall/order/index", "兑换订单", "lucide:shopping-cart", "4"},
                new String[]{"/mall/member", "mall/member/index", "积分管理", "lucide:users", "5"},
                new String[]{"/mall/points-log", "mall/points-log/index", "积分流水", "lucide:receipt-text", "6"},
                new String[]{"/mall/address", "mall/address/index", "会员地址管理", "lucide:map-pin", "7"});
        ensureChildren(rootId, menus, "mall:list");
    }

    private void initPropertyMenus() {
        Long rootId = ensureRoot("/property", "物业管理", 6, "lucide:building");
        List<String[]> menus = List.of(
                new String[]{"/property/stat", "property/stat/index", "物业概览", "lucide:gauge", "1"},
                new String[]{"/property/project", "property/project/index", "物业项目", "lucide:building-2", "2"},
                new String[]{"/property/building", "property/building/index", "楼栋管理", "lucide:building", "3"},
                new String[]{"/property/room", "property/room/index", "房屋管理", "lucide:door-closed", "4"},
                new String[]{"/property/owner", "property/owner/index", "业主档案", "lucide:users-round", "5"},
                new String[]{"/property/repair", "property/repair/index", "报修工单", "lucide:wrench", "6"},
                new String[]{"/property/fee", "property/fee/index", "物业费管理", "lucide:receipt", "7"},
                new String[]{"/property/complaint", "property/complaint/index", "投诉建议", "lucide:message-square-warning", "8"},
                new String[]{"/property/visitor", "property/visitor/index", "访客登记", "lucide:user-check", "9"},
                new String[]{"/property/parking", "property/parking/index", "停车记录", "lucide:car", "10"},
                new String[]{"/property/parking-fee", "property/parking-fee/index", "停车费用", "lucide:credit-card", "11"},
                new String[]{"/property/access", "property/access/index", "门禁记录", "lucide:door-open", "12"});
        ensureChildren(rootId, menus, "property:list");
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

    private void initMallDemoData() {
        Integer categoryCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_category WHERE sys005 = 1", Integer.class);
        if (categoryCount == null || categoryCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mall_category (name, sort, status, remark, sys001, sys005) VALUES
                    ('生活用品', 1, 1, '', NOW(), 1),
                    ('数码周边', 2, 1, '', NOW(), 1),
                    ('虚拟权益', 3, 1, '', NOW(), 1)
                    """);
        }
        Integer goodsCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_goods WHERE sys005 = 1", Integer.class);
        if (goodsCount == null || goodsCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mall_goods (name, category_id, category_name, points, original_price, stock, exchanged, status, sort, description, sys001, sys005) VALUES
                    ('定制保温杯', (SELECT id FROM mall_category WHERE name = '生活用品' AND sys005 = 1 LIMIT 1), '生活用品', 1200, 129.00, 49, 1, 1, 1, '316不锈钢内胆，400ml', NOW(), 1),
                    ('帆布环保袋', (SELECT id FROM mall_category WHERE name = '生活用品' AND sys005 = 1 LIMIT 1), '生活用品', 800, 39.00, 100, 0, 1, 2, '加厚帆布，可折叠', NOW(), 1),
                    ('蓝牙音箱', (SELECT id FROM mall_category WHERE name = '数码周边' AND sys005 = 1 LIMIT 1), '数码周边', 3500, 299.00, 20, 0, 1, 3, '便携防水，续航12小时', NOW(), 1),
                    ('咖啡兑换券', (SELECT id FROM mall_category WHERE name = '虚拟权益' AND sys005 = 1 LIMIT 1), '虚拟权益', 500, 30.00, 99, 1, 1, 4, '全国门店通用中杯券', NOW(), 1)
                    """);
        }
        Integer memberCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_member WHERE sys005 = 1", Integer.class);
        if (memberCount == null || memberCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mall_member (member_no, name, phone, points, total_points, used_points, status, sys001, sys005) VALUES
                    ('HY20261130001', '张伟', '13800000001', 2300, 2800, 500, 1, NOW(), 1),
                    ('HY20261130002', '李娜', '13800000002', 300, 1500, 1200, 1, NOW(), 1),
                    ('HY20261130003', '王强', '13800000003', 800, 800, 0, 1, NOW(), 1)
                    """);
        }
        Integer orderCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_order WHERE sys005 = 1", Integer.class);
        if (orderCount == null || orderCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mall_order (order_no, member_id, member_name, phone, goods_id, goods_name, category_name,
                        points, quantity, total_points, status, receiver, address, ship_time, finish_time, remark, sys001, sys005) VALUES
                    ('DH20261128100001', (SELECT id FROM mall_member WHERE member_no = 'HY20261130001' LIMIT 1), '张伟', '13800000001',
                        (SELECT id FROM mall_goods WHERE name = '咖啡兑换券' AND sys005 = 1 LIMIT 1), '咖啡兑换券', '虚拟权益',
                        500, 1, 500, 2, '张伟', '上海市浦东新区世纪大道100号', NOW(), NOW(), '演示订单', DATE_SUB(NOW(), INTERVAL 2 DAY), 1),
                    ('DH20261129100002', (SELECT id FROM mall_member WHERE member_no = 'HY20261130002' LIMIT 1), '李娜', '13800000002',
                        (SELECT id FROM mall_goods WHERE name = '定制保温杯' AND sys005 = 1 LIMIT 1), '定制保温杯', '生活用品',
                        1200, 1, 1200, 0, '李娜', '杭州市西湖区文三路20号', NULL, NULL, '演示订单', DATE_SUB(NOW(), INTERVAL 1 DAY), 1)
                    """);
            jdbcTemplate.update("""
                    INSERT INTO mall_points_log (member_id, member_name, change_points, before_points, after_points, biz_type, biz_no, remark, operator, sys001, sys005) VALUES
                    ((SELECT id FROM mall_member WHERE member_no = 'HY20261130001' LIMIT 1), '张伟', -500, 2800, 2300, '兑换', 'DH20261128100001', '兑换「咖啡兑换券」x1', '系统', DATE_SUB(NOW(), INTERVAL 2 DAY), 1),
                    ((SELECT id FROM mall_member WHERE member_no = 'HY20261130002' LIMIT 1), '李娜', -1200, 1500, 300, '兑换', 'DH20261129100002', '兑换「定制保温杯」x1', '系统', DATE_SUB(NOW(), INTERVAL 1 DAY), 1)
                    """);
        }
        Integer addressCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM mall_member_address WHERE sys005 = 1", Integer.class);
        if (addressCount == null || addressCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO mall_member_address (member_id, member_name, contact_name, phone, province, city, district, detail_address, postal_code, is_default, remark, sys001, sys005) VALUES
                    ((SELECT id FROM mall_member WHERE member_no = 'HY20261130001' LIMIT 1), '张伟', '张伟', '13800000001', '上海市', '上海市', '浦东新区', '世纪大道100号', '200120', 1, '', NOW(), 1),
                    ((SELECT id FROM mall_member WHERE member_no = 'HY20261130001' LIMIT 1), '张伟', '张伟', '13800000001', '上海市', '上海市', '徐汇区', '漕溪北路88号', '200030', 0, '公司地址', NOW(), 1),
                    ((SELECT id FROM mall_member WHERE member_no = 'HY20261130002' LIMIT 1), '李娜', '李娜', '13800000002', '浙江省', '杭州市', '西湖区', '文三路20号', '310012', 1, '', NOW(), 1)
                    """);
        }
    }

    private void initPropertyDemoData() {
        Integer projectCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_project WHERE sys005 = 1", Integer.class);
        if (projectCount == null || projectCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_project (code, name, project_type, address, manager, phone, area, status, remark, sys001, sys005) VALUES
                    ('XM001', '幸福里小区', '住宅小区', '幸福路66号', '赵主管', '13900000001', 86000.00, 1, '', NOW(), 1),
                    ('XM002', '幸福中心写字楼', '写字楼', '幸福路88号', '周经理', '13900000020', 52000.00, 1, '', NOW(), 1)
                    """);
        }
        Integer buildingCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_building WHERE sys005 = 1", Integer.class);
        if (buildingCount == null || buildingCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_building (code, name, address, floors, units, manager, phone, status, remark, sys001, sys005) VALUES
                    ('A', 'A栋', '幸福里小区1号', 18, 2, '赵主管', '13900000001', 1, '', NOW(), 1),
                    ('B', 'B栋', '幸福里小区2号', 12, 1, '钱主管', '13900000002', 1, '', NOW(), 1)
                    """);
        }
        jdbcTemplate.update("""
                UPDATE property_building b
                JOIN property_project p ON p.name = '幸福里小区'
                SET b.project_id = p.id, b.project_name = p.name, b.building_type = '住宅'
                WHERE b.name IN ('A栋', 'B栋') AND (b.project_id IS NULL OR b.project_id = 0)
                """);
        Integer roomCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_room WHERE sys005 = 1", Integer.class);
        if (roomCount == null || roomCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_room (building_id, building_name, room_no, floor, area, room_type, status, owner_name, remark, sys001, sys005) VALUES
                    ((SELECT id FROM property_building WHERE name = 'A栋' AND sys005 = 1 LIMIT 1), 'A栋', '101', 1, 89.00, '住宅', 2, '张伟', '', NOW(), 1),
                    ((SELECT id FROM property_building WHERE name = 'A栋' AND sys005 = 1 LIMIT 1), 'A栋', '102', 1, 92.00, '住宅', 2, '李娜', '', NOW(), 1),
                    ((SELECT id FROM property_building WHERE name = 'B栋' AND sys005 = 1 LIMIT 1), 'B栋', '201', 2, 88.00, '住宅', 1, '王强', '待入住', NOW(), 1),
                    ((SELECT id FROM property_building WHERE name = 'A栋' AND sys005 = 1 LIMIT 1), 'A栋', '301', 3, 89.00, '住宅', 3, '', '维修中', NOW(), 1)
                    """);
        }
        Integer ownerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_owner WHERE sys005 = 1", Integer.class);
        if (ownerCount == null || ownerCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_owner (name, phone, id_card, building_id, building_name, room_no, owner_type, status, remark, sys001, sys005) VALUES
                    ('张伟', '13800000001', '310101199001011234', (SELECT id FROM property_building WHERE name = 'A栋' AND sys005 = 1 LIMIT 1), 'A栋', '101', '业主', 1, '', NOW(), 1),
                    ('李娜', '13800000002', '330106199202023456', (SELECT id FROM property_building WHERE name = 'A栋' AND sys005 = 1 LIMIT 1), 'A栋', '102', '业主', 1, '', NOW(), 1),
                    ('王强', '13800000003', '440305199503034567', (SELECT id FROM property_building WHERE name = 'B栋' AND sys005 = 1 LIMIT 1), 'B栋', '201', '租户', 1, '', NOW(), 1)
                    """);
        }
        Integer repairCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_repair WHERE sys005 = 1", Integer.class);
        if (repairCount == null || repairCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_repair (repair_no, owner_id, owner_name, phone, building_name, room_no, repair_type, title, content, status, handler, handle_time, remark, sys001, sys005) VALUES
                    ('BX20261129001', (SELECT id FROM property_owner WHERE name = '张伟' AND sys005 = 1 LIMIT 1), '张伟', '13800000001', 'A栋', '101', '水电', '厨房水管漏水', '厨房水槽下方水管接口渗水，需要维修', 1, '维修班-老陈', NOW(), '', DATE_SUB(NOW(), INTERVAL 1 DAY), 1),
                    ('BX20261130002', (SELECT id FROM property_owner WHERE name = '李娜' AND sys005 = 1 LIMIT 1), '李娜', '13800000002', 'A栋', '102', '电梯', '电梯运行异响', 'A栋电梯运行时有明显异响，请检查', 0, '', NULL, '', NOW(), 1)
                    """);
        }
        Integer feeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_fee WHERE sys005 = 1", Integer.class);
        if (feeCount == null || feeCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_fee (bill_no, owner_id, owner_name, building_name, room_no, fee_type, amount, period, status, pay_time, pay_method, remark, sys001, sys005) VALUES
                    ('ZD20261130001', (SELECT id FROM property_owner WHERE name = '张伟' AND sys005 = 1 LIMIT 1), '张伟', 'A栋', '101', '物业费', 356.00, DATE_FORMAT(CURDATE(), '%Y-%m'), 0, NULL, '', '', NOW(), 1),
                    ('ZD20261130002', (SELECT id FROM property_owner WHERE name = '李娜' AND sys005 = 1 LIMIT 1), '李娜', 'A栋', '102', '停车费', 150.00, DATE_FORMAT(CURDATE(), '%Y-%m'), 1, NOW(), '线上缴费', '', NOW(), 1),
                    ('ZD20261130003', (SELECT id FROM property_owner WHERE name = '王强' AND sys005 = 1 LIMIT 1), '王强', 'B栋', '201', '水费', 68.50, DATE_FORMAT(CURDATE(), '%Y-%m'), 2, NULL, '', '', NOW(), 1)
                    """);
        }
        Integer complaintCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_complaint WHERE sys005 = 1", Integer.class);
        if (complaintCount == null || complaintCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_complaint (complaint_no, owner_id, owner_name, phone, building_name, room_no, type, title, content, status, handler, reply, handle_time, sys001, sys005) VALUES
                    ('TS20261130001', (SELECT id FROM property_owner WHERE name = '王强' AND sys005 = 1 LIMIT 1), '王强', '13800000003', 'B栋', '201', '投诉', '夜间装修噪音', '楼上住户夜间装修噪音较大，影响休息', 0, '', '', NULL, NOW(), 1),
                    ('TS20261129002', (SELECT id FROM property_owner WHERE name = '张伟' AND sys005 = 1 LIMIT 1), '张伟', '13800000001', 'A栋', '101', '建议', '增加快递柜', '建议在小区门口增设快递柜', 2, '物业客服', '已联系快递公司，本月内安装', DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), 1)
                    """);
        }
        Integer visitorCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_visitor WHERE sys005 = 1", Integer.class);
        if (visitorCount == null || visitorCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_visitor (visitor_name, phone, reason, host_name, host_phone, building_name, room_no, status, visit_time, leave_time, remark, sys001, sys005) VALUES
                    ('刘洋', '13900000010', '探访朋友', '张伟', '13800000001', 'A栋', '101', 0, NOW(), NULL, '', NOW(), 1),
                    ('陈静', '13900000011', '送货上门', '李娜', '13800000002', 'A栋', '102', 1, DATE_SUB(NOW(), INTERVAL 2 HOUR), DATE_SUB(NOW(), INTERVAL 1 HOUR), '', NOW(), 1)
                    """);
        }
        Integer parkingRecordCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_parking_record WHERE sys005 = 1", Integer.class);
        if (parkingRecordCount == null || parkingRecordCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_parking_record (plate_no, vehicle_type, owner_name, room_no, parking_space, entry_time, exit_time, duration_minutes, amount, status, pay_status, pay_time, pay_method, remark, sys001, sys005) VALUES
                    ('京A12345', '临时', '张伟', 'A栋101', '临时区-01', DATE_SUB(NOW(), INTERVAL 2 HOUR), NULL, 0, 0, 0, 0, NULL, '', '', NOW(), 1),
                    ('沪B88888', '月租', '李娜', 'A栋102', '地库-B12', DATE_SUB(NOW(), INTERVAL 5 HOUR), NULL, 0, 0, 0, 1, NOW(), '月租套餐', '', NOW(), 1),
                    ('京C66666', '临时', '访客-刘洋', 'A栋101', '临时区-02', DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 22 HOUR), 120, 10.00, 1, 1, DATE_SUB(NOW(), INTERVAL 21 HOUR), '线上缴费', '', NOW(), 1)
                    """);
        }
        Integer parkingFeeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_parking_fee WHERE sys005 = 1", Integer.class);
        if (parkingFeeCount == null || parkingFeeCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_parking_fee (fee_no, plate_no, owner_name, room_no, parking_space, fee_type, amount, start_date, end_date, status, pay_time, pay_method, remark, sys001, sys005) VALUES
                    ('TC20261130001', '沪B88888', '李娜', 'A栋102', '地库-B12', '月租', 300.00, DATE_FORMAT(CURDATE(), '%Y-%m-01'), LAST_DAY(CURDATE()), 0, NULL, '', '', NOW(), 1),
                    ('TC20261130002', '京D99999', '王强', 'B栋201', '地库-A08', '年租', 3000.00, DATE_FORMAT(CURDATE(), '%Y-01-01'), DATE_FORMAT(CURDATE(), '%Y-12-31'), 1, NOW(), '线上缴费', '', NOW(), 1),
                    ('TC20261015003', '京E77777', '张伟', 'A栋101', '地库-A01', '月租', 300.00, DATE_SUB(CURDATE(), INTERVAL 1 MONTH), DATE_SUB(CURDATE(), INTERVAL 1 DAY), 2, NULL, '', '', DATE_SUB(NOW(), INTERVAL 1 MONTH), 1)
                    """);
        }
        Integer accessCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_access_record WHERE sys005 = 1", Integer.class);
        if (accessCount == null || accessCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_access_record (person_name, person_type, room_no, device_name, direction, access_time, method, remark, sys001, sys005) VALUES
                    ('张伟', '业主', 'A栋101', '小区东门', '进入', DATE_SUB(NOW(), INTERVAL 3 HOUR), '人脸', '', NOW(), 1),
                    ('李娜', '业主', 'A栋102', 'A栋单元门', '进入', DATE_SUB(NOW(), INTERVAL 2 HOUR), '刷卡', '', NOW(), 1),
                    ('刘洋', '访客', 'A栋101', '小区东门', '进入', DATE_SUB(NOW(), INTERVAL 1 HOUR), '访客码', '探访张伟', NOW(), 1),
                    ('王强', '租户', 'B栋201', '小区西门', '离开', DATE_SUB(NOW(), INTERVAL 30 MINUTE), '人脸', '', NOW(), 1)
                    """);
        }
        Integer officeBuildingCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_building WHERE name = 'A座' AND sys005 = 1", Integer.class);
        if (officeBuildingCount == null || officeBuildingCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_building (project_id, project_name, building_type, code, name, address, floors, units, manager, phone, status, remark, sys001, sys005) VALUES
                    ((SELECT id FROM property_project WHERE name = '幸福中心写字楼' AND sys005 = 1 LIMIT 1), '幸福中心写字楼', '写字楼', 'OFF-A', 'A座', '幸福路88号', 28, 1, '周经理', '13900000020', 1, '', NOW(), 1)
                    """);
        }
        Integer officeRoomCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_room WHERE building_name = 'A座' AND sys005 = 1", Integer.class);
        if (officeRoomCount == null || officeRoomCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_room (building_id, building_name, project_name, room_no, floor, area, room_type, status, owner_name, remark, sys001, sys005) VALUES
                    ((SELECT id FROM property_building WHERE name = 'A座' AND sys005 = 1 LIMIT 1), 'A座', '幸福中心写字楼', '801', 8, 320.00, '办公室', 2, '云启科技有限公司', '', NOW(), 1),
                    ((SELECT id FROM property_building WHERE name = 'A座' AND sys005 = 1 LIMIT 1), 'A座', '幸福中心写字楼', '802', 8, 180.00, '办公室', 2, '蓝海咨询', '', NOW(), 1),
                    ((SELECT id FROM property_building WHERE name = 'A座' AND sys005 = 1 LIMIT 1), 'A座', '幸福中心写字楼', '803', 8, 150.00, '办公室', 1, '', '待租', NOW(), 1)
                    """);
        }
        Integer officeOwnerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM property_owner WHERE project_name = '幸福中心写字楼' AND sys005 = 1", Integer.class);
        if (officeOwnerCount == null || officeOwnerCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO property_owner (name, phone, id_card, building_id, building_name, project_name, company, room_no, owner_type, status, remark, sys001, sys005) VALUES
                    ('陈明', '13800000005', '', (SELECT id FROM property_building WHERE name = 'A座' AND sys005 = 1 LIMIT 1), 'A座', '幸福中心写字楼', '云启科技有限公司', '801', '企业', 1, '', NOW(), 1),
                    ('刘芳', '13800000006', '', (SELECT id FROM property_building WHERE name = 'A座' AND sys005 = 1 LIMIT 1), 'A座', '幸福中心写字楼', '蓝海咨询', '802', '租户', 1, '', NOW(), 1)
                    """);
        }
        jdbcTemplate.update("""
                UPDATE property_room r JOIN property_building b ON r.building_id = b.id
                SET r.project_name = b.project_name
                WHERE (r.project_name IS NULL OR r.project_name = '') AND b.project_name IS NOT NULL AND b.project_name <> ''
                """);
        jdbcTemplate.update("""
                UPDATE property_owner o JOIN property_building b ON o.building_id = b.id
                SET o.project_name = b.project_name
                WHERE (o.project_name IS NULL OR o.project_name = '') AND b.project_name IS NOT NULL AND b.project_name <> ''
                """);
        jdbcTemplate.update("""
                UPDATE property_fee f JOIN property_owner o ON f.owner_id = o.id
                SET f.project_name = o.project_name
                WHERE (f.project_name IS NULL OR f.project_name = '') AND o.project_name IS NOT NULL AND o.project_name <> ''
                """);
    }
}
