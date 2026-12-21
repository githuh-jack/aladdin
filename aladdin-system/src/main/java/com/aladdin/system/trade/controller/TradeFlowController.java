package com.aladdin.system.trade.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.trade.dao.TradeFlowDao;
import com.aladdin.system.trade.entity.TradeFlow;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 网上交易-资金流水
 *
 * @author cles
 * @date 2026/12/01
 */
@RestController
@RequestMapping("/trade/flow")
public class TradeFlowController {

    private final TradeFlowDao flowDao;

    public TradeFlowController(TradeFlowDao flowDao) {
        this.flowDao = flowDao;
    }

    @GetMapping("/page")
    public R<PageResult<TradeFlow>> page(PageQuery pageQuery,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String flowType) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("order_no").like(keyword)
                    .or(new QueryColumn("customer_name").like(keyword)));
        }
        if (flowType != null && !flowType.isBlank()) {
            wrapper.and(new QueryColumn("flow_type").eq(flowType));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<TradeFlow> page = flowDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }
}
