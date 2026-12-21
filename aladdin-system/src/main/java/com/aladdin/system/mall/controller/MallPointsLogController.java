package com.aladdin.system.mall.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.mall.dao.MallPointsLogDao;
import com.aladdin.system.mall.entity.MallPointsLog;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

/**
 * 积分兑换商城-积分流水
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/mall/points-log")
public class MallPointsLogController {

    private final MallPointsLogDao pointsLogDao;

    public MallPointsLogController(MallPointsLogDao pointsLogDao) {
        this.pointsLogDao = pointsLogDao;
    }

    @GetMapping("/page")
    public R<PageResult<MallPointsLog>> page(PageQuery pageQuery,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(required = false) Long memberId,
                                            @RequestParam(required = false) String bizType) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("member_name").like(keyword)
                    .or(new QueryColumn("biz_no").like(keyword))
                    .or(new QueryColumn("remark").like(keyword)));
        }
        if (memberId != null) {
            wrapper.and(new QueryColumn("member_id").eq(memberId));
        }
        if (bizType != null && !bizType.isBlank()) {
            wrapper.and(new QueryColumn("biz_type").eq(bizType));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<MallPointsLog> page = pointsLogDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }
}
