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
 * 企业管理(OA)与仓储管理(WMS)初始化
 * 启动时自动建表并补齐一级菜单、子菜单及管理员授权
 *
 * @author cles
 * @date 2026/11/27
 */
@Component
@Order(value = 3)
public class OaWmsInitRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OaWmsInitRunner.class);

    private final JdbcTemplate jdbcTemplate;
    private final SecurityProperties securityProperties;

    public OaWmsInitRunner(JdbcTemplate jdbcTemplate, SecurityProperties securityProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.securityProperties = securityProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            initTables();
            migrateOaColumns();
            initOaMenus();
            initWmsMenus();
            // 演示公告与人事演示数据仅开发环境写入
            if (securityProperties.isDevMode()) {
                initWelcomeAnnouncement();
                initOaHrDemoData();
            }
            log.info("企业管理/仓储管理初始化完成");
        } catch (Exception e) {
            log.warn("企业管理/仓储管理初始化异常: {}", e.getMessage());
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

    /** 既有 OA 表增补字段 */
    private void migrateOaColumns() {
        ensureColumn("oa_asset", "useful_life",
                "int DEFAULT 60 COMMENT '预计使用月数(直线折旧)'");
        ensureColumn("oa_asset", "residual_rate",
                "decimal(5,2) DEFAULT 5.00 COMMENT '残值率(%)'");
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
        // ==================== OA ====================
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_approval` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `approval_no` varchar(32) DEFAULT '' COMMENT '审批单号',
                  `type` varchar(20) DEFAULT 'other' COMMENT '类型: leave/expense/purchase/seal/travel/other',
                  `title` varchar(200) DEFAULT '' COMMENT '标题',
                  `applicant_id` bigint DEFAULT NULL COMMENT '申请人ID',
                  `applicant_name` varchar(50) DEFAULT '' COMMENT '申请人',
                  `dept_name` varchar(100) DEFAULT '' COMMENT '部门',
                  `amount` decimal(12,2) DEFAULT 0 COMMENT '金额',
                  `start_time` datetime DEFAULT NULL COMMENT '开始时间',
                  `end_time` datetime DEFAULT NULL COMMENT '结束时间',
                  `content` text COMMENT '申请内容',
                  `status` int DEFAULT 0 COMMENT '0待审批 1已通过 2已驳回 3已撤销',
                  `current_approver_id` bigint DEFAULT NULL COMMENT '当前审批人ID',
                  `current_approver_name` varchar(50) DEFAULT '' COMMENT '当前审批人',
                  `finish_time` datetime DEFAULT NULL COMMENT '完成时间',
                  `remark` varchar(500) DEFAULT '' COMMENT '审批意见',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_status` (`status`),
                  KEY `idx_applicant` (`applicant_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_approval_log` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `approval_id` bigint DEFAULT NULL COMMENT '审批单ID',
                  `action` varchar(20) DEFAULT '' COMMENT 'submit/approve/reject/cancel',
                  `operator_id` bigint DEFAULT NULL,
                  `operator_name` varchar(50) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `action_time` datetime DEFAULT NULL,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_approval_id` (`approval_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批记录'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_announcement` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `title` varchar(200) DEFAULT '',
                  `type` varchar(20) DEFAULT 'notice',
                  `content` text,
                  `publisher_id` bigint DEFAULT NULL,
                  `publisher_name` varchar(50) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0草稿 1已发布 2已下线',
                  `top_flag` int DEFAULT 0,
                  `view_count` int DEFAULT 0,
                  `publish_time` datetime DEFAULT NULL,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公告通知'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_schedule` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `title` varchar(200) DEFAULT '',
                  `content` text,
                  `start_time` datetime DEFAULT NULL,
                  `end_time` datetime DEFAULT NULL,
                  `location` varchar(200) DEFAULT '',
                  `user_id` bigint DEFAULT NULL,
                  `user_name` varchar(50) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0未开始 1进行中 2已完成',
                  `remind_flag` int DEFAULT 0,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='日程'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_document` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `name` varchar(200) DEFAULT '',
                  `category` varchar(50) DEFAULT '',
                  `version` varchar(20) DEFAULT 'V1.0',
                  `content` text,
                  `file_url` varchar(500) DEFAULT '',
                  `uploader_id` bigint DEFAULT NULL,
                  `uploader_name` varchar(50) DEFAULT '',
                  `download_count` int DEFAULT 0,
                  `status` int DEFAULT 1 COMMENT '1正常 0停用',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='文档知识库'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_asset` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `asset_no` varchar(32) DEFAULT '',
                  `name` varchar(200) DEFAULT '',
                  `category` varchar(50) DEFAULT '',
                  `spec` varchar(200) DEFAULT '',
                  `brand` varchar(100) DEFAULT '',
                  `purchase_date` date DEFAULT NULL,
                  `price` decimal(12,2) DEFAULT 0,
                  `useful_life` int DEFAULT 60 COMMENT '预计使用月数(直线折旧)',
                  `residual_rate` decimal(5,2) DEFAULT 5.00 COMMENT '残值率(%)',
                  `dept_id` bigint DEFAULT NULL,
                  `dept_name` varchar(100) DEFAULT '',
                  `keeper_id` bigint DEFAULT NULL,
                  `keeper_name` varchar(50) DEFAULT '',
                  `location` varchar(200) DEFAULT '',
                  `status` int DEFAULT 1 COMMENT '1在库 2使用中 3维修中 4已报废',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='固定资产'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_asset_record` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `asset_id` bigint DEFAULT NULL COMMENT '资产ID',
                  `action` varchar(20) DEFAULT '' COMMENT '领用/借用/归还/维修/报废',
                  `operator_id` bigint DEFAULT NULL,
                  `operator_name` varchar(50) DEFAULT '',
                  `receiver` varchar(50) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `action_time` datetime DEFAULT NULL,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_asset_id` (`asset_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资产操作记录'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_contract` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `contract_no` varchar(32) DEFAULT '',
                  `name` varchar(200) DEFAULT '',
                  `contract_type` varchar(20) DEFAULT 'other',
                  `counterparty` varchar(200) DEFAULT '',
                  `amount` decimal(12,2) DEFAULT 0,
                  `sign_date` date DEFAULT NULL,
                  `start_date` date DEFAULT NULL,
                  `end_date` date DEFAULT NULL,
                  `owner_id` bigint DEFAULT NULL,
                  `owner_name` varchar(50) DEFAULT '',
                  `status` int DEFAULT 1 COMMENT '1履行中 2已完成 3已终止',
                  `file_url` varchar(500) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='合同'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_employee` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `employee_no` varchar(32) DEFAULT '' COMMENT '员工编号',
                  `name` varchar(50) DEFAULT '',
                  `gender` varchar(10) DEFAULT '男',
                  `phone` varchar(20) DEFAULT '',
                  `id_card` varchar(32) DEFAULT '',
                  `dept_name` varchar(100) DEFAULT '',
                  `position` varchar(100) DEFAULT '',
                  `entry_date` date DEFAULT NULL COMMENT '入职日期',
                  `status` int DEFAULT 0 COMMENT '0试用期 1在职 2已离职',
                  `leave_date` date DEFAULT NULL COMMENT '离职日期',
                  `education` varchar(50) DEFAULT '',
                  `email` varchar(100) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_employee_no` (`employee_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工档案'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_leave` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `leave_no` varchar(32) DEFAULT '' COMMENT '请假单号',
                  `employee_id` bigint DEFAULT NULL,
                  `employee_name` varchar(50) DEFAULT '',
                  `dept_name` varchar(100) DEFAULT '',
                  `leave_type` varchar(20) DEFAULT '事假' COMMENT '事假/病假/年假/调休/婚假/产假',
                  `start_time` datetime DEFAULT NULL,
                  `end_time` datetime DEFAULT NULL,
                  `days` decimal(5,1) DEFAULT 0,
                  `reason` varchar(500) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0待审批 1已通过 2已驳回 3已撤销',
                  `approver` varchar(50) DEFAULT '',
                  `approve_time` datetime DEFAULT NULL,
                  `approve_remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_leave_no` (`leave_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='请假申请'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `oa_attendance` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `employee_id` bigint DEFAULT NULL,
                  `employee_name` varchar(50) DEFAULT '',
                  `dept_name` varchar(100) DEFAULT '',
                  `check_date` date DEFAULT NULL,
                  `check_in_time` datetime DEFAULT NULL,
                  `check_out_time` datetime DEFAULT NULL,
                  `status` int DEFAULT 0 COMMENT '0正常 1迟到 2早退 3缺卡 4请假',
                  `work_hours` decimal(5,1) DEFAULT 0,
                  `source` varchar(20) DEFAULT '现场签到' COMMENT '现场签到/补卡',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_emp_date` (`employee_id`, `check_date`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='员工签到'
                """);

        // ==================== WMS ====================
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_warehouse` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `code` varchar(32) DEFAULT '' COMMENT '仓库编码',
                  `name` varchar(100) DEFAULT '',
                  `address` varchar(300) DEFAULT '',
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
                  PRIMARY KEY (`id`),
                  KEY `idx_code` (`code`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='仓库'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_zone` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `warehouse_id` bigint DEFAULT NULL,
                  `code` varchar(32) DEFAULT '',
                  `name` varchar(100) DEFAULT '',
                  `zone_type` varchar(20) DEFAULT '存储区' COMMENT '存储区/拣货区/退货区',
                  `status` int DEFAULT 1 COMMENT '1启用 0停用',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_warehouse_id` (`warehouse_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库区'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_location` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `warehouse_id` bigint DEFAULT NULL,
                  `zone_id` bigint DEFAULT NULL,
                  `code` varchar(32) DEFAULT '' COMMENT '库位编码',
                  `name` varchar(100) DEFAULT '',
                  `location_type` varchar(20) DEFAULT '货架',
                  `capacity` int DEFAULT 0 COMMENT '容量，0表示不限制',
                  `status` int DEFAULT 1 COMMENT '1启用 0停用',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_zone_id` (`zone_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库位'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_item` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `sku` varchar(50) DEFAULT '',
                  `name` varchar(200) DEFAULT '',
                  `category` varchar(50) DEFAULT '',
                  `spec` varchar(200) DEFAULT '',
                  `unit` varchar(20) DEFAULT '',
                  `barcode` varchar(64) DEFAULT '',
                  `batch_flag` int DEFAULT 0 COMMENT '是否批次管理 0否 1是',
                  `expiry_flag` int DEFAULT 0 COMMENT '是否效期管理 0否 1是',
                  `safety_stock` decimal(12,2) DEFAULT 0,
                  `max_stock` decimal(12,2) DEFAULT 0,
                  `cost_price` decimal(12,2) DEFAULT 0,
                  `status` int DEFAULT 1 COMMENT '1启用 0停用',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_sku` (`sku`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物料'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_supplier` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `code` varchar(32) DEFAULT '' COMMENT '供应商编码',
                  `name` varchar(200) DEFAULT '',
                  `contact` varchar(50) DEFAULT '',
                  `phone` varchar(20) DEFAULT '',
                  `address` varchar(300) DEFAULT '',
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
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='供应商'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_inbound_order` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_no` varchar(32) DEFAULT '',
                  `order_type` varchar(20) DEFAULT '采购入库',
                  `warehouse_id` bigint DEFAULT NULL,
                  `warehouse_name` varchar(100) DEFAULT '',
                  `supplier_id` bigint DEFAULT NULL,
                  `supplier_name` varchar(200) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0待收货 1已收货 2已上架 3已取消',
                  `creator_id` bigint DEFAULT NULL,
                  `creator_name` varchar(50) DEFAULT '',
                  `receive_time` datetime DEFAULT NULL,
                  `putaway_time` datetime DEFAULT NULL,
                  `remark` varchar(500) DEFAULT '',
                  `item_count` int DEFAULT 0 COMMENT '明细行数',
                  `total_qty` decimal(12,2) DEFAULT 0,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_no` (`order_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入库单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_inbound_item` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_id` bigint DEFAULT NULL,
                  `item_id` bigint DEFAULT NULL,
                  `item_name` varchar(200) DEFAULT '',
                  `sku` varchar(50) DEFAULT '',
                  `unit` varchar(20) DEFAULT '',
                  `qty` decimal(12,2) DEFAULT 0,
                  `received_qty` decimal(12,2) DEFAULT 0,
                  `location_id` bigint DEFAULT NULL,
                  `location_code` varchar(32) DEFAULT '',
                  `batch_no` varchar(50) DEFAULT '' COMMENT '批次号',
                  `production_date` date DEFAULT NULL,
                  `expiry_date` date DEFAULT NULL COMMENT '有效期',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_id` (`order_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='入库单明细'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_outbound_order` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_no` varchar(32) DEFAULT '',
                  `order_type` varchar(20) DEFAULT '销售出库',
                  `warehouse_id` bigint DEFAULT NULL,
                  `warehouse_name` varchar(100) DEFAULT '',
                  `customer` varchar(200) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0待分配 1待拣货 2已拣货 3已发货 4已取消',
                  `creator_id` bigint DEFAULT NULL,
                  `creator_name` varchar(50) DEFAULT '',
                  `picker` varchar(50) DEFAULT '',
                  `ship_time` datetime DEFAULT NULL,
                  `remark` varchar(500) DEFAULT '',
                  `item_count` int DEFAULT 0 COMMENT '明细行数',
                  `total_qty` decimal(12,2) DEFAULT 0,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_no` (`order_no`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='出库单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_outbound_item` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_id` bigint DEFAULT NULL,
                  `item_id` bigint DEFAULT NULL,
                  `item_name` varchar(200) DEFAULT '',
                  `sku` varchar(50) DEFAULT '',
                  `unit` varchar(20) DEFAULT '',
                  `qty` decimal(12,2) DEFAULT 0,
                  `allocated_qty` decimal(12,2) DEFAULT 0,
                  `picked_qty` decimal(12,2) DEFAULT 0,
                  `stock_id` bigint DEFAULT NULL,
                  `location_id` bigint DEFAULT NULL,
                  `location_code` varchar(32) DEFAULT '',
                  `batch_no` varchar(50) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_id` (`order_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='出库单明细'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_stock` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `warehouse_id` bigint DEFAULT NULL,
                  `warehouse_name` varchar(100) DEFAULT '',
                  `location_id` bigint DEFAULT NULL,
                  `location_code` varchar(32) DEFAULT '',
                  `item_id` bigint DEFAULT NULL,
                  `item_name` varchar(200) DEFAULT '',
                  `sku` varchar(50) DEFAULT '',
                  `unit` varchar(20) DEFAULT '',
                  `batch_no` varchar(50) DEFAULT '' COMMENT '批次号',
                  `production_date` date DEFAULT NULL,
                  `expiry_date` date DEFAULT NULL COMMENT '有效期',
                  `qty` decimal(12,2) DEFAULT 0,
                  `locked_qty` decimal(12,2) DEFAULT 0,
                  `cost_price` decimal(12,2) DEFAULT 0,
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_item_location` (`item_id`, `location_id`),
                  KEY `idx_warehouse_id` (`warehouse_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_stock_log` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `biz_type` varchar(20) DEFAULT '' COMMENT '业务类型',
                  `biz_no` varchar(32) DEFAULT '' COMMENT '业务单号',
                  `warehouse_id` bigint DEFAULT NULL,
                  `location_id` bigint DEFAULT NULL,
                  `location_code` varchar(32) DEFAULT '',
                  `item_id` bigint DEFAULT NULL,
                  `item_name` varchar(200) DEFAULT '',
                  `sku` varchar(50) DEFAULT '',
                  `batch_no` varchar(50) DEFAULT '',
                  `change_qty` decimal(12,2) DEFAULT 0,
                  `before_qty` decimal(12,2) DEFAULT 0,
                  `after_qty` decimal(12,2) DEFAULT 0,
                  `operator` varchar(50) DEFAULT '',
                  `remark` varchar(500) DEFAULT '',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_item_id` (`item_id`),
                  KEY `idx_sys001` (`sys001`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='库存流水'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_stocktake` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_no` varchar(32) DEFAULT '',
                  `warehouse_id` bigint DEFAULT NULL,
                  `warehouse_name` varchar(100) DEFAULT '',
                  `status` int DEFAULT 0 COMMENT '0待盘点 1盘点中 2已完成 3已取消',
                  `creator_id` bigint DEFAULT NULL,
                  `creator_name` varchar(50) DEFAULT '',
                  `start_time` datetime DEFAULT NULL,
                  `finish_time` datetime DEFAULT NULL,
                  `remark` varchar(500) DEFAULT '',
                  `item_count` int DEFAULT 0,
                  `diff_count` int DEFAULT 0 COMMENT '差异行数',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='盘点单'
                """);
        list.add("""
                CREATE TABLE IF NOT EXISTS `wms_stocktake_item` (
                  `id` bigint NOT NULL AUTO_INCREMENT,
                  `order_id` bigint DEFAULT NULL,
                  `stock_id` bigint DEFAULT NULL,
                  `location_id` bigint DEFAULT NULL,
                  `location_code` varchar(32) DEFAULT '',
                  `item_id` bigint DEFAULT NULL,
                  `item_name` varchar(200) DEFAULT '',
                  `sku` varchar(50) DEFAULT '',
                  `batch_no` varchar(50) DEFAULT '',
                  `book_qty` decimal(12,2) DEFAULT 0,
                  `actual_qty` decimal(12,2) DEFAULT NULL,
                  `diff_qty` decimal(12,2) DEFAULT 0,
                  `status` int DEFAULT 0 COMMENT '0未盘 1已盘',
                  `sys001` datetime DEFAULT NULL,
                  `sys002` datetime DEFAULT NULL,
                  `sys003` bigint DEFAULT NULL,
                  `sys004` bigint DEFAULT NULL,
                  `sys005` int DEFAULT 1,
                  `sys006` varchar(64) DEFAULT '',
                  `sys007` varchar(64) DEFAULT '',
                  PRIMARY KEY (`id`),
                  KEY `idx_order_id` (`order_id`)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='盘点明细'
                """);
        return list;
    }

    private void initOaMenus() {
        Long rootId = ensureRoot("/oa", "企业管理", 3, "lucide:building-2");
        List<String[]> menus = List.of(
                new String[]{"/oa/approval", "oa/approval/index", "审批中心", "lucide:clipboard-check", "1"},
                new String[]{"/oa/announcement", "oa/announcement/index", "公告通知", "lucide:megaphone", "2"},
                new String[]{"/oa/schedule", "oa/schedule/index", "日程管理", "lucide:calendar-days", "3"},
                new String[]{"/oa/document", "oa/document/index", "文档知识库", "lucide:book-open", "4"},
                new String[]{"/oa/asset", "oa/asset/index", "资产管理", "lucide:package", "5"},
                new String[]{"/oa/contract", "oa/contract/index", "合同管理", "lucide:file-text", "6"},
                new String[]{"/oa/employee", "oa/employee/index", "员工入职", "lucide:user-plus", "7"},
                new String[]{"/oa/leave", "oa/leave/index", "请假管理", "lucide:calendar-off", "8"},
                new String[]{"/oa/attendance", "oa/attendance/index", "签到管理", "lucide:clock", "9"});
        ensureChildren(rootId, menus, "oa:list");
    }

    private void initWmsMenus() {
        Long rootId = ensureRoot("/wms", "仓储管理", 4, "lucide:warehouse");
        List<String[]> menus = List.of(
                new String[]{"/wms/warehouse", "wms/warehouse/index", "仓库库位", "lucide:warehouse", "1"},
                new String[]{"/wms/item", "wms/item/index", "物料档案", "lucide:boxes", "2"},
                new String[]{"/wms/supplier", "wms/supplier/index", "供应商", "lucide:truck", "3"},
                new String[]{"/wms/inbound", "wms/inbound/index", "入库管理", "lucide:arrow-down-to-line", "4"},
                new String[]{"/wms/outbound", "wms/outbound/index", "出库管理", "lucide:arrow-up-from-line", "5"},
                new String[]{"/wms/stock", "wms/stock/index", "库存查询", "lucide:layers", "6"},
                new String[]{"/wms/stocktake", "wms/stocktake/index", "库存盘点", "lucide:clipboard-list", "7"},
                new String[]{"/wms/report", "wms/report/index", "报表分析", "lucide:chart-column", "8"});
        ensureChildren(rootId, menus, "wms:list");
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

    private void initOaHrDemoData() {
        Integer employeeCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM oa_employee", Integer.class);
        if (employeeCount == null || employeeCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO oa_employee (employee_no, name, gender, phone, dept_name, position, entry_date, status, education, email, sys001, sys005) VALUES
                    ('YG20240301001', '张伟', '男', '13800000001', '行政部', '行政主管', '2024-03-01', 1, '本科', 'zhangwei@example.com', NOW(), 1),
                    ('YG20250315002', '李娜', '女', '13800000002', '市场部', '市场专员', '2025-03-15', 1, '本科', 'lina@example.com', NOW(), 1),
                    ('YG20250801003', '王强', '男', '13800000003', '物业部', '维修主管', '2025-08-01', 1, '大专', 'wangqiang@example.com', NOW(), 1),
                    ('YG20261101004', '赵敏', '女', '13800000004', '财务部', '会计', '2026-11-01', 0, '本科', 'zhaomin@example.com', NOW(), 1)
                    """);
        }
        Integer leaveCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM oa_leave", Integer.class);
        if (leaveCount == null || leaveCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO oa_leave (leave_no, employee_id, employee_name, dept_name, leave_type, start_time, end_time, days, reason, status, approver, approve_time, approve_remark, sys001, sys005) VALUES
                    ('QJ20261130001', (SELECT id FROM oa_employee WHERE name = '李娜' LIMIT 1), '李娜', '市场部', '病假',
                        DATE_ADD(CURDATE(), INTERVAL 1 DAY), DATE_ADD(DATE_ADD(CURDATE(), INTERVAL 1 DAY), INTERVAL 8 HOUR), 1.0,
                        '身体不适，需要就医', 0, '', NULL, '', NOW(), 1),
                    ('QJ20261129002', (SELECT id FROM oa_employee WHERE name = '张伟' LIMIT 1), '张伟', '行政部', '年假',
                        DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), 1.0,
                        '家庭事务', 1, '超级管理员', DATE_SUB(NOW(), INTERVAL 4 DAY), '同意', DATE_SUB(NOW(), INTERVAL 5 DAY), 1)
                    """);
        }
        Integer attendanceCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM oa_attendance", Integer.class);
        if (attendanceCount == null || attendanceCount == 0) {
            jdbcTemplate.update("""
                    INSERT INTO oa_attendance (employee_id, employee_name, dept_name, check_date, check_in_time, check_out_time, status, work_hours, source, remark, sys001, sys005) VALUES
                    ((SELECT id FROM oa_employee WHERE name = '张伟' LIMIT 1), '张伟', '行政部', CURDATE(),
                        TIMESTAMP(CURDATE(), '08:52:00'), TIMESTAMP(CURDATE(), '18:10:00'), 0, 9.3, '现场签到', '', NOW(), 1),
                    ((SELECT id FROM oa_employee WHERE name = '李娜' LIMIT 1), '李娜', '市场部', CURDATE(),
                        TIMESTAMP(CURDATE(), '09:20:00'), NULL, 1, 0, '现场签到', '', NOW(), 1),
                    ((SELECT id FROM oa_employee WHERE name = '王强' LIMIT 1), '王强', '物业部', DATE_SUB(CURDATE(), INTERVAL 1 DAY),
                        TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 1 DAY), '08:55:00'), TIMESTAMP(DATE_SUB(CURDATE(), INTERVAL 1 DAY), '18:02:00'), 0, 9.1, '补卡', '', NOW(), 1)
                    """);
        }
    }

    private void initWelcomeAnnouncement() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM oa_announcement", Integer.class);
        if (count == null || count == 0) {
            jdbcTemplate.update("INSERT INTO oa_announcement (title, type, content, publisher_name, status, top_flag, view_count, publish_time, sys001, sys005, sys006) " +
                            "VALUES ('欢迎使用企业管理系统', 'notice', '企业管理系统已上线，包含审批中心、公告通知、日程、文档知识库、资产与合同管理。', '系统', 1, 1, 0, NOW(), NOW(), 1, 'oa')");
        }
    }
}
