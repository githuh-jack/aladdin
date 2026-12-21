package com.aladdin.system.pm.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.system.pm.entity.PmLifecycleLog;
import com.aladdin.system.pm.service.PmLifecycleService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 项目管理系统-生命周期查询
 *
 * @author cles
 * @date 2026/11/26
 */
@PreAuthorize("@pmAuthHelper.canAccess()")
@RestController
@RequestMapping("/pm")
public class PmLifecycleController {

    private final PmLifecycleService lifecycleService;

    public PmLifecycleController(PmLifecycleService lifecycleService) {
        this.lifecycleService = lifecycleService;
    }

    /** 查询生命周期记录 bizType: story/task/case/bug */
    @GetMapping("/lifecycle/{bizType}/{bizId}")
    public R<List<PmLifecycleLog>> logs(@PathVariable String bizType, @PathVariable Long bizId) {
        return R.ok(lifecycleService.logs(bizType, bizId));
    }
}
