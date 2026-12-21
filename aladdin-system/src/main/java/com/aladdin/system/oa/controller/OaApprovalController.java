package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaApprovalDao;
import com.aladdin.system.oa.dao.OaApprovalLogDao;
import com.aladdin.system.oa.entity.OaApproval;
import com.aladdin.system.oa.entity.OaApprovalLog;
import com.aladdin.system.support.SysUserHelper;
import com.aladdin.system.entity.SysDept;
import com.aladdin.system.dao.SysDeptDao;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 企业管理系统-审批中心
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/oa/approval")
public class OaApprovalController {

    private final OaApprovalDao approvalDao;
    private final OaApprovalLogDao logDao;
    private final SysUserHelper userHelper;
    private final SysDeptDao deptDao;

    public OaApprovalController(OaApprovalDao approvalDao, OaApprovalLogDao logDao,
                                SysUserHelper userHelper, SysDeptDao deptDao) {
        this.approvalDao = approvalDao;
        this.logDao = logDao;
        this.userHelper = userHelper;
        this.deptDao = deptDao;
    }

    @GetMapping("/page")
    public R<PageResult<OaApproval>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) Integer status,
                                          @RequestParam(required = false) String type,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Boolean mine) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (type != null && !type.isBlank()) {
            wrapper.and(new QueryColumn("type").eq(type));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("title").like(keyword)
                    .or(new QueryColumn("approval_no").like(keyword))
                    .or(new QueryColumn("applicant_name").like(keyword)));
        }
        if (Boolean.TRUE.equals(mine)) {
            wrapper.and(new QueryColumn("applicant_id").eq(userHelper.currentId()));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<OaApproval> page = approvalDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        OaApproval approval = approvalDao.selectOneById(id);
        if (approval == null) {
            return R.fail("审批单不存在");
        }
        List<OaApprovalLog> logs = logDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("approval_id").eq(id))
                .orderBy(new QueryColumn("id"), true));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", approval);
        data.put("logs", logs);
        return R.ok(data);
    }

    @PostMapping
    @Transactional(rollbackFor = Exception.class)
    public R<Void> submit(@RequestBody OaApproval approval) {
        approval.setId(null);
        approval.setApprovalNo(genNo("SP"));
        approval.setApplicantId(userHelper.currentId());
        approval.setApplicantName(userHelper.currentName());
        if (approval.getDeptName() == null || approval.getDeptName().isBlank()) {
            approval.setDeptName(currentDeptName());
        }
        if (approval.getTitle() == null || approval.getTitle().isBlank()) {
            return R.fail("审批标题不能为空");
        }
        approval.setStatus(0);
        approval.setFinishTime(null);
        approval.setSys001(LocalDateTime.now());
        approval.setSys005(1);
        approvalDao.insert(approval);
        addLog(approval.getId(), "submit", "提交审批", null);
        return R.ok();
    }

    @PostMapping("/{id}/approve")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> approve(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        return finish(id, 1, "approve", "审批通过", body);
    }

    @PostMapping("/{id}/reject")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> reject(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        return finish(id, 2, "reject", "审批驳回", body);
    }

    /**
     * 撤销审批：仅待审批状态可撤销，撤销后写入审批日志
     */
    @PostMapping("/{id}/cancel")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> cancel(@PathVariable Long id) {
        OaApproval approval = approvalDao.selectOneById(id);
        if (approval == null) {
            return R.fail("审批单不存在");
        }
        if (approval.getStatus() == null || approval.getStatus() != 0) {
            return R.fail("仅待审批的单据可以撤销");
        }
        approval.setStatus(3);
        approval.setFinishTime(LocalDateTime.now());
        approvalDao.update(approval);
        addLog(id, "cancel", "申请人撤销", null);
        return R.ok();
    }

    private R<Void> finish(Long id, int status, String action, String logAction, Map<String, String> body) {
        OaApproval approval = approvalDao.selectOneById(id);
        if (approval == null) {
            return R.fail("审批单不存在");
        }
        if (approval.getStatus() == null || approval.getStatus() != 0) {
            return R.fail("该审批单已处理");
        }
        String remark = body == null ? null : body.get("remark");
        approval.setStatus(status);
        approval.setRemark(remark);
        approval.setFinishTime(LocalDateTime.now());
        approval.setCurrentApproverId(userHelper.currentId());
        approval.setCurrentApproverName(userHelper.currentName());
        approvalDao.update(approval);
        addLog(id, action, logAction, remark);
        return R.ok();
    }

    private void addLog(Long approvalId, String action, String label, String remark) {
        OaApprovalLog log = new OaApprovalLog();
        log.setApprovalId(approvalId);
        log.setAction(action);
        log.setOperatorId(userHelper.currentId());
        log.setOperatorName(userHelper.currentName());
        log.setRemark(remark == null || remark.isBlank() ? label : remark);
        log.setActionTime(LocalDateTime.now());
        log.setSys001(LocalDateTime.now());
        log.setSys005(1);
        logDao.insert(log);
    }

    private String currentDeptName() {
        var user = userHelper.current();
        if (user == null || user.getDeptId() == null) {
            return "";
        }
        SysDept dept = deptDao.selectOneById(user.getDeptId());
        return dept == null ? "" : dept.getDeptName();
    }

    private String genNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
