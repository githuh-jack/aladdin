package com.aladdin.system.train.service;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.train.dao.TrAttendanceDao;
import com.aladdin.system.train.dao.TrEnrollDao;
import com.aladdin.system.train.dao.TrLessonLogDao;
import com.aladdin.system.train.dao.TrPackageDao;
import com.aladdin.system.train.dao.TrScheduleDao;
import com.aladdin.system.train.entity.TrAttendance;
import com.aladdin.system.train.entity.TrEnroll;
import com.aladdin.system.train.entity.TrLessonLog;
import com.aladdin.system.train.entity.TrPackage;
import com.aladdin.system.train.entity.TrSchedule;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.aladdin.system.train.entity.table.TrEnrollTableDef.TR_ENROLL;

/**
 * 培训系统-课时账务
 * 余额 = total_lessons - used_lessons；所有变动必须先写流水，再按幂等键防重
 *
 * @author cles
 * @date 2026/12/15
 */
@Service
public class TrLessonService {

    private final TrScheduleDao trScheduleDao;
    private final TrEnrollDao trEnrollDao;
    private final TrLessonLogDao trLessonLogDao;
    private final TrAttendanceDao trAttendanceDao;
    private final TrPackageDao trPackageDao;

    public TrLessonService(TrScheduleDao trScheduleDao, TrEnrollDao trEnrollDao,
                           TrLessonLogDao trLessonLogDao, TrAttendanceDao trAttendanceDao,
                           TrPackageDao trPackageDao) {
        this.trScheduleDao = trScheduleDao;
        this.trEnrollDao = trEnrollDao;
        this.trLessonLogDao = trLessonLogDao;
        this.trAttendanceDao = trAttendanceDao;
        this.trPackageDao = trPackageDao;
    }

    /**
     * 按排课消课：到课/缺勤扣1课时，请假不扣；重复提交自动跳过
     *
     * @param attendance 学员考勤状态(1到课 2请假 3缺勤)，未指定默认到课
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> consume(Long scheduleId, List<Long> studentIds,
                                       Map<Long, Integer> attendance, Long operatorId) {
        TrSchedule schedule = trScheduleDao.selectOneById(scheduleId);
        if (schedule == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "排课不存在");
        }
        if (schedule.getStatus() != null && schedule.getStatus() != 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                    schedule.getStatus() == 1 ? "该课时已消课" : "该课时已取消");
        }
        List<TrEnroll> enrolls = trEnrollDao.selectListByQuery(QueryWrapper.create()
                .where(TR_ENROLL.CLASS_ID.eq(schedule.getClassId()))
                .and(TR_ENROLL.STATUS.eq(1)));
        int consumed = 0;
        int skipped = 0;
        int leave = 0;
        int expired = 0;
        for (TrEnroll enroll : enrolls) {
            if (studentIds != null && !studentIds.isEmpty() && !studentIds.contains(enroll.getStudentId())) {
                continue;
            }
            int attendStatus = attendance == null ? 1
                    : attendance.getOrDefault(enroll.getStudentId(), 1);
            saveAttendance(schedule, enroll, attendStatus);
            if (attendStatus == 2) {
                leave++;
                continue;
            }
            String requestNo = "SC" + scheduleId + "_" + enroll.getId();
            Long duplicated = trLessonLogDao.selectCountByQuery(QueryWrapper.create()
                    .where(new com.mybatisflex.core.query.QueryColumn("request_no").eq(requestNo)));
            if (duplicated != null && duplicated > 0) {
                skipped++;
                continue;
            }
            if (isExpired(enroll)) {
                expired++;
                continue;
            }
            int total = safe(enroll.getTotalLessons());
            int used = safe(enroll.getUsedLessons());
            if (used >= total) {
                skipped++;
                continue;
            }
            TrEnroll update = new TrEnroll();
            update.setUsedLessons(used + 1);
            int rows = trEnrollDao.updateByQuery(update, QueryWrapper.create()
                    .where(TR_ENROLL.ID.eq(enroll.getId()))
                    .and(TR_ENROLL.USED_LESSONS.eq(used)));
            if (rows == 0) {
                throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "课时余额已变化，请刷新后重试");
            }
            TrLessonLog log = new TrLessonLog();
            log.setEnrollId(enroll.getId());
            log.setStudentId(enroll.getStudentId());
            log.setClassId(enroll.getClassId());
            log.setLessonId(scheduleId);
            log.setChangeType(2);
            log.setDelta(-1);
            log.setBalanceAfter(total - used - 1);
            log.setRequestNo(requestNo);
            log.setOperatorId(operatorId);
            log.setRemark("第" + Objects.toString(schedule.getLessonNo(), "") + "次课消课"
                    + (attendStatus == 3 ? "(缺勤)" : ""));
            log.setSys001(LocalDateTime.now());
            log.setSys005(1);
            trLessonLogDao.insert(log);
            consumed++;
        }
        // 有课时过期时保留未消课状态，续费后可再次消课(已扣课学员由幂等键跳过)
        if (expired == 0) {
            schedule.setStatus(1);
            trScheduleDao.update(schedule);
        }
        Map<String, Object> result = new HashMap<>();
        result.put("consumed", consumed);
        result.put("skipped", skipped);
        result.put("leave", leave);
        result.put("expired", expired);
        return result;
    }

    /** 记录/更新考勤 */
    private void saveAttendance(TrSchedule schedule, TrEnroll enroll, int status) {
        TrAttendance exists = trAttendanceDao.selectOneByQuery(QueryWrapper.create()
                .where(new com.mybatisflex.core.query.QueryColumn("schedule_id").eq(schedule.getId()))
                .and(new com.mybatisflex.core.query.QueryColumn("enroll_id").eq(enroll.getId())));
        if (exists == null) {
            TrAttendance item = new TrAttendance();
            item.setScheduleId(schedule.getId());
            item.setEnrollId(enroll.getId());
            item.setStudentId(enroll.getStudentId());
            item.setClassId(enroll.getClassId());
            item.setStatus(status);
            item.setRemark("");
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            trAttendanceDao.insert(item);
        } else {
            exists.setStatus(status);
            trAttendanceDao.update(exists);
        }
    }

    /** 课包全部过期则不可再消课 */
    private boolean isExpired(TrEnroll enroll) {
        List<TrPackage> packages = trPackageDao.selectListByQuery(QueryWrapper.create()
                .where(new com.mybatisflex.core.query.QueryColumn("enroll_id").eq(enroll.getId())));
        if (packages.isEmpty()) {
            return false;
        }
        LocalDate today = LocalDate.now();
        return packages.stream().noneMatch(p -> p.getExpireDate() == null || !p.getExpireDate().isBefore(today));
    }

    /**
     * 人工调整课时(补录/赠送/纠错)，正数增加、负数扣减
     */
    @Transactional(rollbackFor = Exception.class)
    public void adjust(Long enrollId, int delta, String remark, Long operatorId) {
        if (delta == 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "调整课时不能为0");
        }
        TrEnroll enroll = trEnrollDao.selectOneById(enrollId);
        if (enroll == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "课时账户不存在");
        }
        int total = safe(enroll.getTotalLessons());
        int used = safe(enroll.getUsedLessons());
        int newTotal = total + delta;
        if (newTotal < used) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(),
                    "调整后总课时不能小于已消课时(" + used + ")");
        }
        TrEnroll update = new TrEnroll();
        update.setTotalLessons(newTotal);
        int rows = trEnrollDao.updateByQuery(update, QueryWrapper.create()
                .where(TR_ENROLL.ID.eq(enrollId))
                .and(TR_ENROLL.TOTAL_LESSONS.eq(total)));
        if (rows == 0) {
            throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "课时余额已变化，请刷新后重试");
        }
        TrLessonLog log = new TrLessonLog();
        log.setEnrollId(enrollId);
        log.setStudentId(enroll.getStudentId());
        log.setClassId(enroll.getClassId());
        log.setChangeType(5);
        log.setDelta(delta);
        log.setBalanceAfter(newTotal - used);
        log.setRequestNo("AD" + enrollId + "_" + System.currentTimeMillis());
        log.setOperatorId(operatorId);
        log.setRemark(remark == null ? "人工调整课时" : remark);
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        trLessonLogDao.insert(log);
    }

    private int safe(Integer value) {
        return value == null ? 0 : value;
    }
}
