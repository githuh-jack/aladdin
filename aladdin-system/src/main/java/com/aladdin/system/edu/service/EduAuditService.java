package com.aladdin.system.edu.service;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.system.edu.dao.EduAuditLogDao;
import com.aladdin.system.edu.entity.EduAuditLog;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 教学域-操作审计服务(写日志失败不影响主流程)
 *
 * @author cles
 * @date 2026/12/17
 */
@Service
public class EduAuditService {

    private static final Logger log = LoggerFactory.getLogger(EduAuditService.class);

    private final EduAuditLogDao auditLogDao;

    public EduAuditService(EduAuditLogDao auditLogDao) {
        this.auditLogDao = auditLogDao;
    }

    public void record(String domain, Long operatorId, String operatorName,
                       String action, String bizType, Long bizId, String detail) {
        try {
            EduAuditLog item = new EduAuditLog();
            item.setDomain(domain);
            item.setOperatorId(operatorId);
            item.setOperatorName(operatorName == null ? "" : operatorName);
            item.setAction(action);
            item.setBizType(bizType == null ? "" : bizType);
            item.setBizId(bizId);
            item.setDetail(detail == null ? "" : detail);
            item.setSys001(LocalDateTime.now());
            item.setSys005(1);
            auditLogDao.insert(item);
        } catch (Exception e) {
            log.warn("写入教学域审计日志失败: {}", e.getMessage());
        }
    }

    public PageResult<EduAuditLog> page(String domain, PageQuery pageQuery, String keyword, String action) {
        QueryWrapper wrapper = QueryWrapper.create().where(new QueryColumn("domain").eq(domain));
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(new QueryColumn("operator_name").like(keyword)
                    .or(new QueryColumn("detail").like(keyword)));
        }
        if (action != null && !action.isEmpty()) {
            wrapper.and(new QueryColumn("action").eq(action));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<EduAuditLog> page = auditLogDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords());
    }
}
