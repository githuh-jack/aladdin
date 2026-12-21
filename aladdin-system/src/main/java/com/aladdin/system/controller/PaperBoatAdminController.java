package com.aladdin.system.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 传信纸船应用管理接口
 * 查询应用相关表(biz_前缀，需先在应用管理页执行"初始化相关表"建表)
 *
 * @author cles
 * @date 2026/09/22
 */
@RestController
@RequestMapping("/system/paperBoat")
public class PaperBoatAdminController {

    private static final String DATETIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * 分页查询公共方法
     */
    private PageResult<Map<String, Object>> pageQuery(String table, PageQuery pq,
                                                      StringBuilder where, List<Object> args, String orderBy) {
        return pageQuery("*", table, pq, where, args, orderBy);
    }

    /**
     * 分页查询公共方法(支持自定义SELECT列与JOIN，from子句直接传入)
     */
    private PageResult<Map<String, Object>> pageQuery(String selectColumns, String from, PageQuery pq,
                                                      StringBuilder where, List<Object> args, String orderBy) {
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + from + where, Long.class, args.toArray());
        List<Object> listArgs = new ArrayList<>(args);
        listArgs.add(pq.getLimit());
        listArgs.add((pq.getPage() - 1) * pq.getLimit());
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT " + selectColumns + " FROM " + from + where + " ORDER BY " + orderBy + " LIMIT ? OFFSET ?", listArgs.toArray());
        // 日期字段格式化为字符串，便于前端展示
        SimpleDateFormat sdf = new SimpleDateFormat(DATETIME_PATTERN);
        for (Map<String, Object> row : rows) {
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (entry.getValue() instanceof Date) {
                    entry.setValue(sdf.format((Date) entry.getValue()));
                }
            }
        }
        return new PageResult<>(pq.getPage(), pq.getLimit(), total == null ? 0 : total, rows);
    }

    private void like(StringBuilder where, List<Object> args, String column, String keyword) {
        if (keyword != null && !keyword.isEmpty()) {
            where.append(" AND ").append(column).append(" LIKE ?");
            args.add("%" + keyword + "%");
        }
    }

    /** 按用户笔名/编号过滤(编号精确匹配，笔名模糊匹配) */
    private void userKeyword(StringBuilder where, List<Object> args, String alias, String keyword) {
        if (keyword != null && !keyword.isEmpty()) {
            where.append(" AND (").append(alias).append(".nickname LIKE ? OR ").append(alias).append(".user_no = ?)");
            args.add("%" + keyword + "%");
            args.add(keyword);
        }
    }

    /**
     * 首页分析：用户/信件/铜钱/邀请等基础数据聚合
     */
    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<Map<String, Object>> dashboard() {
        Integer tableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                        "WHERE table_schema = DATABASE() AND table_name = 'biz_user'", Integer.class);
        if (tableCount == null || tableCount == 0) {
            return R.ok(emptyDashboard());
        }
        Map<String, Object> result = new LinkedHashMap<>();

        Map<String, Object> users = new LinkedHashMap<>();
        users.put("total", count("SELECT COUNT(*) FROM biz_user WHERE sys005 = 1"));
        users.put("today", count("SELECT COUNT(*) FROM biz_user WHERE sys005 = 1 AND DATE(sys001) = CURDATE()"));
        users.put("week", count("SELECT COUNT(*) FROM biz_user WHERE sys005 = 1 AND sys001 >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)"));
        result.put("users", users);

        Map<String, Object> letters = new LinkedHashMap<>();
        letters.put("total", count("SELECT COUNT(*) FROM biz_letter WHERE sys005 = 1"));
        letters.put("today", count("SELECT COUNT(*) FROM biz_letter WHERE sys005 = 1 AND send_time >= CURDATE()"));
        letters.put("sent", count("SELECT COUNT(*) FROM biz_letter WHERE sys005 = 1 AND status IN (1, 2)"));
        letters.put("read", count("SELECT COUNT(*) FROM biz_letter WHERE sys005 = 1 AND status = 2"));
        letters.put("publicCount", count("SELECT COUNT(*) FROM biz_letter WHERE sys005 = 1 AND is_public = 1"));
        letters.put("abnormal", count("SELECT COUNT(*) FROM biz_letter WHERE sys005 = 1 AND abnormal = 1"));
        result.put("letters", letters);

        Map<String, Object> coins = new LinkedHashMap<>();
        coins.put("income", sum("SELECT COALESCE(SUM(change_amount), 0) FROM biz_coin_log WHERE sys005 = 1 AND change_amount > 0"));
        coins.put("expense", sum("SELECT COALESCE(SUM(-change_amount), 0) FROM biz_coin_log WHERE sys005 = 1 AND change_amount < 0"));
        coins.put("todayIncome", sum("SELECT COALESCE(SUM(change_amount), 0) FROM biz_coin_log WHERE sys005 = 1 AND change_amount > 0 AND DATE(sys001) = CURDATE()"));
        coins.put("todayExpense", sum("SELECT COALESCE(SUM(-change_amount), 0) FROM biz_coin_log WHERE sys005 = 1 AND change_amount < 0 AND DATE(sys001) = CURDATE()"));
        result.put("coins", coins);

        Map<String, Object> invites = new LinkedHashMap<>();
        invites.put("total", count("SELECT COUNT(*) FROM biz_invite_log WHERE sys005 = 1"));
        invites.put("rewardCoins", sum("SELECT COALESCE(SUM(reward_coins), 0) FROM biz_invite_log WHERE sys005 = 1"));
        result.put("invites", invites);
        result.put("rewardCoins", sum("SELECT COALESCE(SUM(change_amount), 0) FROM biz_coin_log " +
                "WHERE sys005 = 1 AND log_type IN ('reward', 'register')"));

        // 近14天趋势：新增用户 / 寄出信件
        LocalDate startDate = LocalDate.now().minusDays(13);
        String startDay = startDate.format(DateTimeFormatter.ISO_DATE);
        Map<String, Long> userTrend = dailyCounts(
                "SELECT DATE_FORMAT(sys001, '%Y-%m-%d') AS d, COUNT(*) AS c FROM biz_user " +
                        "WHERE sys005 = 1 AND sys001 >= ? GROUP BY d", startDay);
        Map<String, Long> letterTrend = dailyCounts(
                "SELECT DATE_FORMAT(send_time, '%Y-%m-%d') AS d, COUNT(*) AS c FROM biz_letter " +
                        "WHERE sys005 = 1 AND send_time >= ? GROUP BY d", startDay);
        List<String> dates = new ArrayList<>();
        List<Long> userSeries = new ArrayList<>();
        List<Long> letterSeries = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            String day = startDate.plusDays(i).toString();
            dates.add(day);
            userSeries.add(userTrend.getOrDefault(day, 0L));
            letterSeries.add(letterTrend.getOrDefault(day, 0L));
        }
        Map<String, Object> trend = new LinkedHashMap<>();
        trend.put("dates", dates);
        trend.put("users", userSeries);
        trend.put("letters", letterSeries);
        result.put("trend", trend);

        // 铜钱流水构成
        result.put("coinTypes", jdbcTemplate.queryForList(
                "SELECT log_type AS type, COUNT(*) AS count, COALESCE(SUM(ABS(change_amount)), 0) AS amount " +
                        "FROM biz_coin_log WHERE sys005 = 1 GROUP BY log_type ORDER BY COUNT(*) DESC"));

        // 最近信件
        List<Map<String, Object>> recentLetters = jdbcTemplate.queryForList(
                "SELECT l.id, l.title, l.status, l.is_public, l.send_time, " +
                        "su.nickname AS sender_name, ru.nickname AS receiver_name " +
                        "FROM biz_letter l " +
                        "LEFT JOIN biz_user su ON l.sender_id = su.id " +
                        "LEFT JOIN biz_user ru ON l.receiver_id = ru.id " +
                        "WHERE l.sys005 = 1 ORDER BY l.id DESC LIMIT 8");
        SimpleDateFormat sdf = new SimpleDateFormat(DATETIME_PATTERN);
        for (Map<String, Object> row : recentLetters) {
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                if (entry.getValue() instanceof Date) {
                    entry.setValue(sdf.format((Date) entry.getValue()));
                }
            }
        }
        result.put("recentLetters", recentLetters);

        // 滚动动态：登录/注册/信件/邀请/订单
        List<Map<String, Object>> activities = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT user_name AS name, UNIX_TIMESTAMP(login_time) AS ts, " +
                        "DATE_FORMAT(login_time, '%m-%d %H:%i') AS t, code FROM biz_login_log " +
                        "WHERE sys005 = 1 AND login_time IS NOT NULL ORDER BY login_time DESC LIMIT 10")) {
            boolean success = row.get("code") == null || ((Number) row.get("code")).intValue() == 1;
            addActivity(activities, "login",
                    displayName(row.get("name")) + (success ? " 登录" : " 登录失败"),
                    row.get("ts"), row.get("t"));
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT nickname AS name, UNIX_TIMESTAMP(sys001) AS ts, DATE_FORMAT(sys001, '%m-%d %H:%i') AS t " +
                        "FROM biz_user WHERE sys005 = 1 AND sys001 IS NOT NULL ORDER BY sys001 DESC LIMIT 10")) {
            addActivity(activities, "user",
                    displayName(row.get("name")) + " 注册加入", row.get("ts"), row.get("t"));
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT su.nickname AS name, l.title, UNIX_TIMESTAMP(l.send_time) AS ts, " +
                        "DATE_FORMAT(l.send_time, '%m-%d %H:%i') AS t FROM biz_letter l " +
                        "LEFT JOIN biz_user su ON l.sender_id = su.id " +
                        "WHERE l.sys005 = 1 AND l.send_time IS NOT NULL ORDER BY l.send_time DESC LIMIT 10")) {
            addActivity(activities, "letter",
                    displayName(row.get("name")) + " 寄出信件「" + displayTitle(row.get("title")) + "」",
                    row.get("ts"), row.get("t"));
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT u.nickname AS name, i.reward_coins, UNIX_TIMESTAMP(i.sys001) AS ts, " +
                        "DATE_FORMAT(i.sys001, '%m-%d %H:%i') AS t FROM biz_invite_log i " +
                        "LEFT JOIN biz_user u ON i.user_id = u.id " +
                        "WHERE i.sys005 = 1 AND i.sys001 IS NOT NULL ORDER BY i.sys001 DESC LIMIT 10")) {
            addActivity(activities, "invite",
                    displayName(row.get("name")) + " 邀请好友获得 " + row.get("reward_coins") + " 文",
                    row.get("ts"), row.get("t"));
        }
        if (hasTable("biz_order")) {
            for (Map<String, Object> row : jdbcTemplate.queryForList(
                    "SELECT u.nickname AS name, o.item_name, UNIX_TIMESTAMP(o.sys001) AS ts, " +
                            "DATE_FORMAT(o.sys001, '%m-%d %H:%i') AS t FROM biz_order o " +
                            "LEFT JOIN biz_user u ON o.user_id = u.id " +
                            "WHERE o.sys005 = 1 AND o.sys001 IS NOT NULL ORDER BY o.sys001 DESC LIMIT 10")) {
                addActivity(activities, "order",
                        displayName(row.get("name")) + " 购买「" + displayTitle(row.get("item_name")) + "」",
                        row.get("ts"), row.get("t"));
            }
        }
        activities.sort((a, b) -> Double.compare(
                ((Number) b.get("_ts")).doubleValue(), ((Number) a.get("_ts")).doubleValue()));
        if (activities.size() > 20) {
            activities = new ArrayList<>(activities.subList(0, 20));
        }
        for (Map<String, Object> item : activities) {
            item.remove("_ts");
        }
        result.put("activities", activities);
        return R.ok(result);
    }

    private void addActivity(List<Map<String, Object>> activities, String type,
                             String content, Object timestamp, Object displayTime) {
        if (timestamp == null) {
            return;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", type);
        item.put("content", content);
        item.put("time", displayTime);
        item.put("_ts", timestamp);
        activities.add(item);
    }

    private String displayName(Object name) {
        return name == null || name.toString().isEmpty() ? "某用户" : name.toString();
    }

    private String displayTitle(Object title) {
        return title == null || title.toString().isEmpty() ? "无标题" : title.toString();
    }

    private boolean hasTable(String tableName) {
        Integer value = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables " +
                        "WHERE table_schema = DATABASE() AND table_name = ?", Integer.class, tableName);
        return value != null && value > 0;
    }

    /** 应用相关表未初始化时的空概览 */
    private Map<String, Object> emptyDashboard() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("users", Map.of("total", 0, "today", 0, "week", 0));
        result.put("letters", Map.of("total", 0, "today", 0, "sent", 0, "read", 0,
                "publicCount", 0, "abnormal", 0));
        result.put("coins", Map.of("income", 0, "expense", 0, "todayIncome", 0, "todayExpense", 0));
        result.put("invites", Map.of("total", 0, "rewardCoins", 0));
        result.put("rewardCoins", 0);
        List<String> dates = new ArrayList<>();
        LocalDate start = LocalDate.now().minusDays(13);
        for (int i = 0; i < 14; i++) {
            dates.add(start.plusDays(i).toString());
        }
        Map<String, Object> trend = new LinkedHashMap<>();
        trend.put("dates", dates);
        trend.put("users", java.util.Collections.nCopies(14, 0));
        trend.put("letters", java.util.Collections.nCopies(14, 0));
        result.put("trend", trend);
        result.put("coinTypes", List.of());
        result.put("recentLetters", List.of());
        result.put("activities", List.of());
        return result;
    }

    private long count(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private BigDecimal sum(String sql) {
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class);
        return value == null ? BigDecimal.ZERO : value;
    }

    private Map<String, Long> dailyCounts(String sql, Object... args) {
        Map<String, Long> map = new HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, args)) {
            Object day = row.get("d");
            Object count = row.get("c");
            if (day != null) {
                map.put(day.toString(), count == null ? 0L : ((Number) count).longValue());
            }
        }
        return map;
    }

    /**
     * 应用用户列表
     */
    @GetMapping("/user/list")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<PageResult<Map<String, Object>>> userList(PageQuery pq, @RequestParam(required = false) String username) {
        StringBuilder where = new StringBuilder(" WHERE sys005 = 1");
        List<Object> args = new ArrayList<>();
        like(where, args, "username", username);
        like(where, args, "nickname", username);
        return R.ok(pageQuery("biz_user", pq, where, args, "id ASC"));
    }

    /**
     * 信件列表(JOIN用户表返回笔名/编号，不暴露用户ID)
     */
    @GetMapping("/letter/list")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<PageResult<Map<String, Object>>> letterList(PageQuery pq, @RequestParam(required = false) String keyword) {
        String from = "biz_letter l " +
                "LEFT JOIN biz_user su ON l.sender_id = su.id " +
                "LEFT JOIN biz_user ru ON l.receiver_id = ru.id";
        String columns = "l.*, su.nickname AS sender_name, su.user_no AS sender_no, " +
                "ru.nickname AS receiver_name, ru.user_no AS receiver_no";
        StringBuilder where = new StringBuilder(" WHERE l.sys005 = 1");
        List<Object> args = new ArrayList<>();
        userKeyword(where, args, "su", keyword);
        return R.ok(pageQuery(columns, from, pq, where, args, "l.id DESC"));
    }

    /**
     * 铜钱流水列表(JOIN用户表返回编号/笔名，不暴露用户ID)
     */
    @GetMapping("/coin/list")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<PageResult<Map<String, Object>>> coinList(PageQuery pq, @RequestParam(required = false) String keyword) {
        String from = "biz_coin_log c LEFT JOIN biz_user u ON c.user_id = u.id";
        String columns = "c.*, u.nickname AS user_name, u.user_no AS user_no";
        StringBuilder where = new StringBuilder(" WHERE c.sys005 = 1");
        List<Object> args = new ArrayList<>();
        userKeyword(where, args, "u", keyword);
        return R.ok(pageQuery(columns, from, pq, where, args, "c.id DESC"));
    }

    /**
     * 奖励记录列表(奖励发放流水：注册/每日奖励等，来自 biz_coin_log)
     */
    @GetMapping("/reward/list")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<PageResult<Map<String, Object>>> rewardList(PageQuery pq, @RequestParam(required = false) String keyword) {
        String from = "biz_coin_log c LEFT JOIN biz_user u ON c.user_id = u.id";
        String columns = "c.id, c.user_id, u.user_no AS user_no, u.nickname AS user_name, " +
                "c.log_type AS reward_type, c.change_amount AS reward_coins, c.remark, c.sys001 AS reward_date";
        StringBuilder where = new StringBuilder(" WHERE c.sys005 = 1 AND c.log_type IN ('reward', 'register')");
        List<Object> args = new ArrayList<>();
        userKeyword(where, args, "u", keyword);
        return R.ok(pageQuery(columns, from, pq, where, args, "c.id DESC"));
    }

    /**
     * 邀请记录列表
     */
    @GetMapping("/invite/list")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<PageResult<Map<String, Object>>> inviteList(PageQuery pq, @RequestParam(required = false) Long userId) {
        StringBuilder where = new StringBuilder(" WHERE sys005 = 1");
        List<Object> args = new ArrayList<>();
        if (userId != null) {
            where.append(" AND user_id = ?");
            args.add(userId);
        }
        return R.ok(pageQuery("biz_invite_log", pq, where, args, "id DESC"));
    }

    /**
     * 应用配置列表
     */
    @GetMapping("/config/list")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<PageResult<Map<String, Object>>> configList(PageQuery pq, @RequestParam(required = false) String configKey) {
        StringBuilder where = new StringBuilder(" WHERE sys005 = 1");
        List<Object> args = new ArrayList<>();
        like(where, args, "config_key", configKey);
        return R.ok(pageQuery("biz_config", pq, where, args, "id ASC"));
    }

    /**
     * 保存应用配置(新增或按config_key更新)
     */
    @PostMapping("/config/save")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<Boolean> saveConfig(@RequestBody Map<String, String> body) {
        String configKey = body.get("config_key");
        String configValue = body.getOrDefault("config_value", "");
        String remark = body.getOrDefault("remark", "");
        if (configKey == null || configKey.isEmpty()) {
            return R.fail("配置键不能为空");
        }
        jdbcTemplate.update("INSERT INTO biz_config (config_key, config_value, remark, sys001, sys003, sys005, sys006) " +
                        "VALUES (?, ?, ?, NOW(), 1, 1, 'system') " +
                        "ON DUPLICATE KEY UPDATE config_value = VALUES(config_value), remark = VALUES(remark), sys002 = NOW()",
                configKey, configValue, remark);
        return R.ok(true);
    }

    /**
     * 删除应用配置
     */
    @PostMapping("/config/remove/{id}")
    @PreAuthorize("hasAuthority('app:paperBoat:list')")
    public R<Boolean> removeConfig(@org.springframework.web.bind.annotation.PathVariable Long id) {
        jdbcTemplate.update("DELETE FROM biz_config WHERE id = ?", id);
        return R.ok(true);
    }
}
