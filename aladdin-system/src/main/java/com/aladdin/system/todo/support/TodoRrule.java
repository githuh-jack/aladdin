package com.aladdin.system.todo.support;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 轻量 iCalendar RRULE 解析与展开
 * 支持 FREQ(DAILY/WEEKLY/MONTHLY/YEARLY)、INTERVAL、BYDAY、BYMONTHDAY、COUNT、UNTIL，
 * 例：FREQ=WEEKLY;INTERVAL=1;BYDAY=MO,TU,WE,TH,FR
 *
 * @author cles
 * @date 2026/12/24
 */
public final class TodoRrule {

    private static final Set<String> FREQS = Set.of("DAILY", "WEEKLY", "MONTHLY", "YEARLY");

    /** 单次展开最多扫描的周期数，避免异常规则导致死循环 */
    private static final int MAX_PERIODS = 8000;

    private static final Map<String, DayOfWeek> DAY_CODES = new LinkedHashMap<>();

    static {
        DAY_CODES.put("MO", DayOfWeek.MONDAY);
        DAY_CODES.put("TU", DayOfWeek.TUESDAY);
        DAY_CODES.put("WE", DayOfWeek.WEDNESDAY);
        DAY_CODES.put("TH", DayOfWeek.THURSDAY);
        DAY_CODES.put("FR", DayOfWeek.FRIDAY);
        DAY_CODES.put("SA", DayOfWeek.SATURDAY);
        DAY_CODES.put("SU", DayOfWeek.SUNDAY);
    }

    private final String freq;
    private final int interval;
    private final Set<DayOfWeek> byDay;
    private final Set<Integer> byMonthDay;
    private final Integer count;
    private final LocalDateTime until;

    private TodoRrule(String freq, int interval, Set<DayOfWeek> byDay,
                      Set<Integer> byMonthDay, Integer count, LocalDateTime until) {
        this.freq = freq;
        this.interval = interval;
        this.byDay = byDay;
        this.byMonthDay = byMonthDay;
        this.count = count;
        this.until = until;
    }

    /**
     * 解析循环规则，空字符串返回 null；非法规则抛出 IllegalArgumentException
     */
    public static TodoRrule parse(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String raw = text.trim();
        if (raw.regionMatches(true, 0, "RRULE:", 0, 6)) {
            raw = raw.substring(6);
        }
        Map<String, String> parts = new LinkedHashMap<>();
        for (String segment : raw.split(";")) {
            int index = segment.indexOf('=');
            if (index <= 0) {
                continue;
            }
            parts.put(segment.substring(0, index).trim().toUpperCase(),
                    segment.substring(index + 1).trim().toUpperCase());
        }
        String freq = parts.get("FREQ");
        if (freq == null || !FREQS.contains(freq)) {
            throw new IllegalArgumentException("循环规则缺少合法的 FREQ(DAILY/WEEKLY/MONTHLY/YEARLY)");
        }
        int interval = 1;
        if (parts.containsKey("INTERVAL")) {
            interval = parseInt(parts.get("INTERVAL"), "INTERVAL");
            if (interval < 1 || interval > 99) {
                throw new IllegalArgumentException("循环间隔需在 1-99 之间");
            }
        }
        Set<DayOfWeek> byDay = EnumSet.noneOf(DayOfWeek.class);
        if (parts.containsKey("BYDAY")) {
            for (String token : parts.get("BYDAY").split(",")) {
                String code = token.trim();
                if (code.length() > 2) {
                    // 形如 1MO/2FR 的序号写法仅取星期部分
                    code = code.substring(code.length() - 2);
                }
                DayOfWeek day = DAY_CODES.get(code);
                if (day == null) {
                    throw new IllegalArgumentException("BYDAY 含非法星期值: " + token);
                }
                byDay.add(day);
            }
        }
        Set<Integer> byMonthDay = new java.util.HashSet<>();
        if (parts.containsKey("BYMONTHDAY")) {
            for (String token : parts.get("BYMONTHDAY").split(",")) {
                int day = parseInt(token.trim(), "BYMONTHDAY");
                if (day < 1 || day > 31) {
                    throw new IllegalArgumentException("BYMONTHDAY 需在 1-31 之间");
                }
                byMonthDay.add(day);
            }
        }
        Integer count = null;
        if (parts.containsKey("COUNT")) {
            count = parseInt(parts.get("COUNT"), "COUNT");
            if (count < 1 || count > 9999) {
                throw new IllegalArgumentException("COUNT 需在 1-9999 之间");
            }
        }
        LocalDateTime until = null;
        if (parts.containsKey("UNTIL")) {
            until = parseUntil(parts.get("UNTIL"));
        }
        return new TodoRrule(freq, interval, byDay, byMonthDay, count, until);
    }

    /**
     * 展开 [rangeStart, rangeEnd] 内的所有发生时间
     *
     * @param base      循环起点(含具体时分)
     * @param rangeStart 查询起点，可为 null
     * @param rangeEnd   查询终点
     * @param max        最多返回条数
     */
    public List<LocalDateTime> expand(LocalDateTime base, LocalDateTime rangeStart,
                                      LocalDateTime rangeEnd, int max) {
        List<LocalDateTime> result = new ArrayList<>();
        if (base == null || rangeEnd == null || max <= 0) {
            return result;
        }
        LocalDateTime start = rangeStart == null ? base : rangeStart;
        if (rangeEnd.isBefore(start)) {
            return result;
        }
        LocalDateTime limit = until != null && until.isBefore(rangeEnd) ? until : rangeEnd;
        LocalTime time = base.toLocalTime();
        LocalDate baseDate = base.toLocalDate();
        int periodIndex = count == null
                ? Math.max(0, estimatePeriodIndex(baseDate, start.toLocalDate()) - 1)
                : 0;
        int produced = 0;
        for (int k = periodIndex; k < periodIndex + MAX_PERIODS; k++) {
            boolean stop = false;
            for (LocalDate date : periodDates(baseDate, k)) {
                if (date.isBefore(baseDate)) {
                    continue;
                }
                LocalDateTime occur = LocalDateTime.of(date, time);
                if (until != null && occur.isAfter(until)) {
                    stop = true;
                    break;
                }
                if (count != null && produced >= count) {
                    stop = true;
                    break;
                }
                produced++;
                if (occur.isAfter(limit)) {
                    stop = true;
                    break;
                }
                if (!occur.isBefore(start)) {
                    result.add(occur);
                    if (result.size() >= max) {
                        return result;
                    }
                }
            }
            if (stop) {
                break;
            }
            if (periodStart(baseDate, k + 1).isAfter(limit.toLocalDate())) {
                break;
            }
        }
        return result;
    }

    /**
     * 取 after 之后的第一个发生时间；系列已结束返回 null
     */
    public LocalDateTime nextOccurrence(LocalDateTime base, LocalDateTime after) {
        List<LocalDateTime> list = expand(base, after, after.plusYears(5), 1);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 估算查询起点所在的周期序号，用于跳过无关的历史周期 */
    private int estimatePeriodIndex(LocalDate base, LocalDate start) {
        switch (freq) {
            case "DAILY": {
                return (int) (ChronoUnit.DAYS.between(base, start) / interval);
            }
            case "WEEKLY": {
                LocalDate baseWeek = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                LocalDate startWeek = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                return (int) (ChronoUnit.WEEKS.between(baseWeek, startWeek) / interval);
            }
            case "MONTHLY": {
                return (int) (ChronoUnit.MONTHS.between(YearMonth.from(base).atDay(1),
                        YearMonth.from(start).atDay(1)) / interval);
            }
            case "YEARLY": {
                return (start.getYear() - base.getYear()) / interval;
            }
            default:
                return 0;
        }
    }

    /** 第 k 个周期的起始日期，用于提前结束判断 */
    private LocalDate periodStart(LocalDate base, int k) {
        switch (freq) {
            case "DAILY":
                return base.plusDays((long) k * interval);
            case "WEEKLY":
                return base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        .plusWeeks((long) k * interval);
            case "MONTHLY":
                return YearMonth.from(base).plusMonths((long) k * interval).atDay(1);
            case "YEARLY":
                return LocalDate.of(base.getYear() + k * interval, 1, 1);
            default:
                return base;
        }
    }

    /** 生成第 k 个周期内命中的日期，按日期升序 */
    private List<LocalDate> periodDates(LocalDate base, int k) {
        List<LocalDate> dates = new ArrayList<>();
        switch (freq) {
            case "DAILY": {
                LocalDate date = base.plusDays((long) k * interval);
                if (byDay.isEmpty() || byDay.contains(date.getDayOfWeek())) {
                    dates.add(date);
                }
                return dates;
            }
            case "WEEKLY": {
                LocalDate weekStart = base.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                        .plusWeeks((long) k * interval);
                Set<DayOfWeek> days = byDay.isEmpty() ? EnumSet.of(base.getDayOfWeek()) : byDay;
                for (DayOfWeek day : days) {
                    dates.add(weekStart.with(TemporalAdjusters.nextOrSame(day)));
                }
                Collections.sort(dates);
                return dates;
            }
            case "MONTHLY": {
                YearMonth month = YearMonth.from(base).plusMonths((long) k * interval);
                Set<Integer> days = byMonthDay.isEmpty() ? Set.of(base.getDayOfMonth()) : byMonthDay;
                for (Integer day : days) {
                    dates.add(month.atDay(Math.min(day, month.lengthOfMonth())));
                }
                Collections.sort(dates);
                return dates;
            }
            case "YEARLY": {
                int year = base.getYear() + k * interval;
                YearMonth month = YearMonth.of(year, base.getMonth());
                dates.add(month.atDay(Math.min(base.getDayOfMonth(), month.lengthOfMonth())));
                return dates;
            }
            default:
                return dates;
        }
    }

    private static int parseInt(String value, String field) {
        try {
            return Integer.parseInt(value == null ? "" : value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " 不是合法数字: " + value);
        }
    }

    private static LocalDateTime parseUntil(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException("UNTIL 不能为空");
        }
        try {
            if (text.endsWith("Z")) {
                // UTC 时间转本地时区
                ZonedDateTime utc = ZonedDateTime.parse(text.replace("Z", "+00:00"),
                        DateTimeFormatter.ISO_OFFSET_DATE_TIME);
                return utc.withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
            }
            if (text.length() == 8) {
                return LocalDate.parse(text, DateTimeFormatter.BASIC_ISO_DATE).atTime(23, 59, 59);
            }
            if (text.contains("T")) {
                return LocalDateTime.parse(text.replace("T", " ").replace("Z", ""),
                        DateTimeFormatter.ofPattern("yyyyMMdd HHmmss"));
            }
            if (text.contains(":")) {
                return text.length() == 10
                        ? LocalDate.parse(text).atTime(23, 59, 59)
                        : LocalDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            }
            if (text.length() == 10) {
                return LocalDate.parse(text).atTime(23, 59, 59);
            }
            return LocalDate.parse(text).atTime(23, 59, 59);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("UNTIL 格式不合法: " + value);
        }
    }

    public String getFreq() {
        return freq;
    }

    public int getInterval() {
        return interval;
    }
}
