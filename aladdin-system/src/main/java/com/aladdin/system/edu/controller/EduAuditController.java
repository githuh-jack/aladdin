package com.aladdin.system.edu.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.entity.EduAuditLog;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.edu.service.EduContextService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 教学域-操作审计查询(管理员)
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/edu/audit")
public class EduAuditController {

    private final EduAuditService auditService;
    private final EduContextService contextService;

    public EduAuditController(EduAuditService auditService, EduContextService contextService) {
        this.auditService = auditService;
        this.contextService = contextService;
    }

    @GetMapping("/page")
    public R<PageResult<EduAuditLog>> page(PageQuery pageQuery,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String action,
                                           @RequestParam(required = false) String domain) {
        EduContextService.Context ctx = contextService.resolve(domain);
        if (!ctx.admin) {
            return R.fail(GlobalErrorCode.FORBIDDEN.getCode(), "仅管理员可查看审计日志");
        }
        return R.ok(auditService.page(ctx.domain, pageQuery, keyword, action));
    }
}
