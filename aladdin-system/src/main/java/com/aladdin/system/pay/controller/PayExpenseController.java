package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.edu.service.EduAuditService;
import com.aladdin.system.pay.dao.PayExpenseDao;
import com.aladdin.system.pay.entity.PayExpense;
import com.aladdin.system.pay.service.PayAuthHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 统一收费中心-财务支出
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/expense")
public class PayExpenseController {

    private static final List<String> CATEGORIES = List.of(
            "rent", "salary", "teaching", "office", "marketing", "equipment", "other");
    private static final DateTimeFormatter DAY_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final PayExpenseDao expenseDao;
    private final PayAuthHelper auth;
    private final EduAuditService auditService;

    public PayExpenseController(PayExpenseDao expenseDao, PayAuthHelper auth, EduAuditService auditService) {
        this.expenseDao = expenseDao;
        this.auth = auth;
        this.auditService = auditService;
    }

    @GetMapping("/page")
    public R<PageResult<PayExpense>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String category,
                                          @RequestParam(required = false) Integer status,
                                          @RequestParam(required = false) String startDate,
                                          @RequestParam(required = false) String endDate) {
        auth.require(PayAuthHelper.EXPENSE_VIEW);
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(new QueryColumn("expense_no").like(keyword)
                    .or(new QueryColumn("payee").like(keyword))
                    .or(new QueryColumn("remark").like(keyword)));
        }
        if (category != null && !category.isEmpty()) {
            wrapper.and(new QueryColumn("category").eq(category));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (startDate != null && !startDate.isEmpty()) {
            wrapper.and(new QueryColumn("expense_date").ge(startDate));
        }
        if (endDate != null && !endDate.isEmpty()) {
            wrapper.and(new QueryColumn("expense_date").le(endDate));
        }
        wrapper.orderBy(new QueryColumn("expense_date"), false).orderBy(new QueryColumn("id"), false);
        Page<PayExpense> page = expenseDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping("/save")
    public R<PayExpense> save(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.EXPENSE_EDIT);
        PayAuthHelper.PayUser operator = auth.current();
        PayExpense expense = build(body, operator);
        insertWithNo(expense);
        auditService.record("pay", operator.id, operator.name, "录入支出", "pay_expense", expense.getId(),
                expense.getExpenseNo() + " " + expense.getCategory() + " " + expense.getAmount() + " 元");
        return R.ok("支出录入成功", expense);
    }

    @PostMapping("/update")
    public R<PayExpense> update(@RequestBody Map<String, Object> body) {
        auth.require(PayAuthHelper.EXPENSE_EDIT);
        Long id = toLong(body.get("id"));
        if (id == null) {
            return R.fail("请选择支出记录");
        }
        PayExpense exists = expenseDao.selectOneById(id);
        if (exists == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        if (exists.getStatus() != null && exists.getStatus() == 0) {
            return R.fail("已作废的支出不能修改");
        }
        PayAuthHelper.PayUser operator = auth.current();
        PayExpense expense = build(body, operator);
        expense.setId(id);
        expense.setExpenseNo(exists.getExpenseNo());
        expenseDao.update(expense);
        auditService.record("pay", operator.id, operator.name, "修改支出", "pay_expense", id,
                exists.getExpenseNo() + " 金额:" + expense.getAmount());
        return R.ok("支出修改成功", expenseDao.selectOneById(id));
    }

    @PostMapping("/void/{id}")
    public R<Void> voidExpense(@PathVariable Long id) {
        auth.require(PayAuthHelper.EXPENSE_EDIT);
        PayExpense exists = expenseDao.selectOneById(id);
        if (exists == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        exists.setStatus(0);
        expenseDao.update(exists);
        PayAuthHelper.PayUser operator = auth.current();
        auditService.record("pay", operator.id, operator.name, "作废支出", "pay_expense", id,
                exists.getExpenseNo() + " 金额:" + exists.getAmount());
        return R.ok();
    }

    @GetMapping("/export")
    public void export(@RequestParam(required = false) String startDate,
                       @RequestParam(required = false) String endDate,
                       HttpServletResponse response) throws IOException {
        auth.require(PayAuthHelper.EXPENSE_VIEW);
        QueryWrapper wrapper = QueryWrapper.create()
                .where(new QueryColumn("status").eq(1));
        if (startDate != null && !startDate.isEmpty()) {
            wrapper.and(new QueryColumn("expense_date").ge(startDate));
        }
        if (endDate != null && !endDate.isEmpty()) {
            wrapper.and(new QueryColumn("expense_date").le(endDate));
        }
        wrapper.orderBy(new QueryColumn("expense_date"), false).orderBy(new QueryColumn("id"), false);
        List<PayExpense> list = expenseDao.selectListByQuery(wrapper);
        response.setContentType("text/csv;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=pay_expenses.csv");
        PrintWriter writer = response.getWriter();
        writer.write('\ufeff');
        writer.println("支出单号,分类,金额,支出日期,收款方,支付方式,经办人,备注");
        for (PayExpense expense : list) {
            writer.println(String.join(",",
                    csv(expense.getExpenseNo()),
                    csv(categoryText(expense.getCategory())),
                    expense.getAmount() == null ? "0.00" : expense.getAmount().toPlainString(),
                    csv(expense.getExpenseDate() == null ? "" : expense.getExpenseDate().toString()),
                    csv(expense.getPayee()),
                    csv(expense.getPayWay()),
                    csv(expense.getOperatorName()),
                    csv(expense.getRemark())));
        }
        writer.flush();
    }

    private PayExpense build(Map<String, Object> body, PayAuthHelper.PayUser operator) {
        String category = str(body.get("category"));
        if (category == null || !CATEGORIES.contains(category)) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择支出分类");
        }
        BigDecimal amount = decimal(body.get("amount"));
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "支出金额必须大于0");
        }
        String date = str(body.get("expenseDate"));
        LocalDate expenseDate;
        try {
            expenseDate = date == null || date.isEmpty() ? LocalDate.now() : LocalDate.parse(date);
        } catch (Exception e) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "支出日期格式不正确");
        }
        PayExpense expense = new PayExpense();
        expense.setCategory(category);
        expense.setAmount(amount.setScale(2, RoundingMode.HALF_UP));
        expense.setExpenseDate(expenseDate);
        expense.setPayee(str(body.get("payee")));
        expense.setPayWay(str(body.get("payWay")));
        expense.setVoucherFileId(toLong(body.get("voucherFileId")));
        expense.setRemark(str(body.get("remark")));
        expense.setOperatorId(operator.id);
        expense.setOperatorName(operator.name);
        expense.setStatus(1);
        expense.setSys001(LocalDateTime.now());
        expense.setSys005(1);
        return expense;
    }

    private void insertWithNo(PayExpense expense) {
        for (int i = 0; i < 8; i++) {
            expense.setId(null);
            expense.setExpenseNo("EXP" + LocalDate.now().format(DAY_FORMATTER)
                    + String.format("%04d", ThreadLocalRandom.current().nextInt(0, 10000)));
            try {
                expenseDao.insert(expense);
                return;
            } catch (Exception e) {
                if (!isDuplicate(e)) {
                    throw e;
                }
            }
        }
        throw new BusinessException(GlobalErrorCode.BUSINESS_ERROR.getCode(), "支出单号生成失败");
    }

    private boolean isDuplicate(Throwable e) {
        Throwable cause = e;
        while (cause != null) {
            if (cause instanceof DuplicateKeyException) {
                return true;
            }
            String message = cause.getMessage();
            if (message != null && (message.contains("Duplicate entry") || message.contains("uk_"))) {
                return true;
            }
            cause = cause.getCause();
        }
        return false;
    }

    private String categoryText(String category) {
        if (category == null) {
            return "";
        }
        switch (category) {
            case "rent":
                return "房租";
            case "salary":
                return "工资";
            case "teaching":
                return "教学支出";
            case "office":
                return "办公费用";
            case "marketing":
                return "推广费用";
            case "equipment":
                return "设备采购";
            default:
                return "其他";
        }
    }

    private BigDecimal decimal(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "金额格式不正确");
        }
    }

    private Long toLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String str(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
