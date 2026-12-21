package com.aladdin.system.pm.service;

import com.aladdin.system.pm.dao.PmLifecycleLogDao;
import com.aladdin.system.pm.dao.PmUserDao;
import com.aladdin.system.pm.entity.PmLifecycleLog;
import com.aladdin.system.pm.entity.PmUser;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.aladdin.system.pm.entity.table.PmLifecycleLogTableDef.PM_LIFECYCLE_LOG;

/**
 * 项目管理系统-生命周期记录服务
 * 统一记录需求(story)、任务(task)、用例(case)、缺陷(bug)的操作轨迹
 *
 * @author cles
 * @date 2026/11/26
 */
@Service
public class PmLifecycleService {

    private final PmLifecycleLogDao lifecycleLogDao;
    private final PmUserDao pmUserDao;

    public PmLifecycleService(PmLifecycleLogDao lifecycleLogDao, PmUserDao pmUserDao) {
        this.lifecycleLogDao = lifecycleLogDao;
        this.pmUserDao = pmUserDao;
    }

    /** 记录一条生命周期操作 */
    public void log(String bizType, Long bizId, String action, Long fromUserId, Long toUserId,
                    BigDecimal hours, String remark) {
        if (bizType == null || bizId == null) {
            return;
        }
        PmLifecycleLog log = new PmLifecycleLog();
        log.setBizType(bizType);
        log.setBizId(bizId);
        log.setAction(action);
        log.setFromUserId(fromUserId);
        log.setToUserId(toUserId);
        log.setHours(hours);
        log.setRemark(remark == null ? "" : remark);
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        log.setSys006("pm");
        lifecycleLogDao.insert(log);
    }

    /** 查询指定业务对象的生命周期记录(带操作人名称) */
    public List<PmLifecycleLog> logs(String bizType, Long bizId) {
        List<PmLifecycleLog> logs = lifecycleLogDao.selectListByQuery(QueryWrapper.create()
                .where(PM_LIFECYCLE_LOG.BIZ_TYPE.eq(bizType))
                .and(PM_LIFECYCLE_LOG.BIZ_ID.eq(bizId))
                .orderBy(PM_LIFECYCLE_LOG.ID, true));
        fillUserNames(logs);
        return logs;
    }

    private void fillUserNames(List<PmLifecycleLog> logs) {
        if (logs == null || logs.isEmpty()) {
            return;
        }
        List<Long> userIds = new ArrayList<>();
        logs.forEach(l -> {
            if (l.getFromUserId() != null) {
                userIds.add(l.getFromUserId());
            }
            if (l.getToUserId() != null) {
                userIds.add(l.getToUserId());
            }
        });
        List<Long> distinctIds = userIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, PmUser> userMap = distinctIds.isEmpty() ? new HashMap<>()
                : pmUserDao.selectListByIds(distinctIds).stream()
                .collect(Collectors.toMap(PmUser::getId, u -> u, (a, b) -> a));
        logs.forEach(l -> {
            PmUser from = userMap.get(l.getFromUserId());
            PmUser to = userMap.get(l.getToUserId());
            l.setFromUserName(from == null ? "" : from.getRealName());
            l.setToUserName(to == null ? "" : to.getRealName());
        });
    }
}
