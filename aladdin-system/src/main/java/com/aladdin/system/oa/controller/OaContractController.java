package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaContractDao;
import com.aladdin.system.oa.entity.OaContract;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 企业管理系统-合同管理
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/oa/contract")
public class OaContractController {

    private final OaContractDao contractDao;

    public OaContractController(OaContractDao contractDao) {
        this.contractDao = contractDao;
    }

    @GetMapping("/page")
    public R<PageResult<OaContract>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) Integer status,
                                          @RequestParam(required = false) String contractType,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Boolean expiring) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (contractType != null && !contractType.isBlank()) {
            wrapper.and(new QueryColumn("contract_type").eq(contractType));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("contract_no").like(keyword))
                    .or(new QueryColumn("counterparty").like(keyword)));
        }
        if (Boolean.TRUE.equals(expiring)) {
            LocalDate today = LocalDate.now();
            wrapper.and(new QueryColumn("end_date").ge(today))
                    .and(new QueryColumn("end_date").le(today.plusDays(30)))
                    .and(new QueryColumn("status").eq(1));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<OaContract> page = contractDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/stat")
    public R<Map<String, Object>> stat() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", contractDao.selectCountByQuery(QueryWrapper.create()));
        data.put("running", contractDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("status").eq(1))));
        data.put("finished", contractDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("status").eq(2))));
        data.put("terminated", contractDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("status").eq(3))));
        LocalDate today = LocalDate.now();
        data.put("expiring", contractDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("end_date").ge(today))
                .and(new QueryColumn("end_date").le(today.plusDays(30)))
                .and(new QueryColumn("status").eq(1))));
        return R.ok(data);
    }

    @GetMapping("/{id}")
    public R<OaContract> detail(@PathVariable Long id) {
        return R.ok(contractDao.selectOneById(id));
    }

    @PostMapping
    public R<Void> create(@RequestBody OaContract item) {
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(java.time.LocalDateTime.now());
        item.setSys005(1);
        return contractDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody OaContract item) {
        if (item.getId() == null) {
            return R.fail("缺少合同ID");
        }
        return contractDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /** 合同续签：原合同置为已完成，并按新起止日期生成续签合同 */
    @PostMapping("/{id}/renew")
    public R<Void> renew(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        OaContract old = contractDao.selectOneById(id);
        if (old == null) {
            return R.fail("合同不存在");
        }
        if (old.getStatus() != null && old.getStatus() == 3) {
            return R.fail("已终止的合同不能续签");
        }
        Object endDateValue = body.get("endDate");
        if (endDateValue == null || String.valueOf(endDateValue).isBlank()) {
            return R.fail("请填写续签后的结束日期");
        }
        LocalDate newEnd;
        try {
            newEnd = LocalDate.parse(String.valueOf(endDateValue).trim());
        } catch (Exception e) {
            return R.fail("结束日期格式应为 yyyy-MM-dd");
        }
        LocalDate newStart = old.getEndDate() == null ? LocalDate.now() : old.getEndDate().plusDays(1);
        if (newEnd.isBefore(newStart)) {
            return R.fail("续签结束日期不能早于开始日期");
        }
        OaContract renewal = new OaContract();
        renewal.setContractNo(genNo());
        renewal.setName(old.getName());
        renewal.setContractType(old.getContractType());
        renewal.setCounterparty(old.getCounterparty());
        Object amount = body.get("amount");
        renewal.setAmount(amount == null || String.valueOf(amount).isBlank()
                ? old.getAmount() : new java.math.BigDecimal(String.valueOf(amount)));
        renewal.setSignDate(LocalDate.now());
        renewal.setStartDate(newStart);
        renewal.setEndDate(newEnd);
        renewal.setOwnerId(old.getOwnerId());
        renewal.setOwnerName(old.getOwnerName());
        renewal.setStatus(1);
        renewal.setFileUrl(old.getFileUrl());
        renewal.setRemark("由合同 " + (old.getContractNo() == null ? old.getId() : old.getContractNo()) + " 续签");
        renewal.setSys001(LocalDateTime.now());
        renewal.setSys005(1);
        contractDao.insert(renewal);

        old.setStatus(2);
        old.setSys002(LocalDateTime.now());
        contractDao.update(old);
        return R.ok();
    }

    /** 合同终止 */
    @PostMapping("/{id}/terminate")
    public R<Void> terminate(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        OaContract contract = contractDao.selectOneById(id);
        if (contract == null) {
            return R.fail("合同不存在");
        }
        if (contract.getStatus() != null && contract.getStatus() == 3) {
            return R.fail("合同已终止");
        }
        contract.setStatus(3);
        String reason = body == null ? "" : body.getOrDefault("remark", "");
        if (reason != null && !reason.isBlank()) {
            contract.setRemark((contract.getRemark() == null ? "" : contract.getRemark())
                    + " 终止原因：" + reason);
        }
        contract.setSys002(LocalDateTime.now());
        return contractDao.update(contract) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return contractDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private String genNo() {
        return "HT" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
