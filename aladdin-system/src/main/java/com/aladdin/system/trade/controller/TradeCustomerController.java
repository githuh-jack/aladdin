package com.aladdin.system.trade.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.trade.dao.TradeCustomerDao;
import com.aladdin.system.trade.dao.TradeOrderDao;
import com.aladdin.system.trade.entity.TradeCustomer;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 网上交易-买家管理
 *
 * @author cles
 * @date 2026/12/01
 */
@RestController
@RequestMapping("/trade/customer")
public class TradeCustomerController {

    private final TradeCustomerDao customerDao;
    private final TradeOrderDao orderDao;

    public TradeCustomerController(TradeCustomerDao customerDao, TradeOrderDao orderDao) {
        this.customerDao = customerDao;
        this.orderDao = orderDao;
    }

    @GetMapping("/page")
    public R<PageResult<TradeCustomer>> page(PageQuery pageQuery,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("phone").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<TradeCustomer> page = customerDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 下单可选买家：仅正常状态 */
    @GetMapping("/list")
    public R<List<TradeCustomer>> list() {
        return R.ok(customerDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("id"), false)));
    }

    @GetMapping("/{id}")
    public R<TradeCustomer> detail(@PathVariable Long id) {
        TradeCustomer customer = customerDao.selectOneById(id);
        return customer == null ? R.fail("买家不存在") : R.ok(customer);
    }

    @PostMapping
    public R<Void> create(@RequestBody TradeCustomer item) {
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        item.setId(null);
        item.setOrderCount(0);
        item.setTotalSpent(BigDecimal.ZERO);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return customerDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody TradeCustomer item) {
        if (item.getId() == null) {
            return R.fail("买家ID不能为空");
        }
        R<Void> check = validate(item);
        if (check != null) {
            return check;
        }
        TradeCustomer old = customerDao.selectOneById(item.getId());
        if (old == null) {
            return R.fail("买家不存在");
        }
        item.setOrderCount(old.getOrderCount());
        item.setTotalSpent(old.getTotalSpent());
        return customerDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        Long orderCount = orderDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("customer_id").eq(id)));
        if (orderCount != null && orderCount > 0) {
            return R.fail("该买家存在交易订单，无法删除，可改为停用");
        }
        return customerDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private R<Void> validate(TradeCustomer item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("买家姓名不能为空");
        }
        if (item.getPhone() == null || item.getPhone().isBlank()) {
            return R.fail("联系电话不能为空");
        }
        return null;
    }
}
