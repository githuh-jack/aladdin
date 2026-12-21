package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyVisitorDao;
import com.aladdin.system.property.entity.PropertyVisitor;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 物业管理-访客登记
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/visitor")
public class PropertyVisitorController {

    private final PropertyVisitorDao visitorDao;

    public PropertyVisitorController(PropertyVisitorDao visitorDao) {
        this.visitorDao = visitorDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyVisitor>> page(PageQuery pageQuery,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("visitor_name").like(keyword)
                    .or(new QueryColumn("host_name").like(keyword))
                    .or(new QueryColumn("phone").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyVisitor> page = visitorDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    public R<Void> create(@RequestBody PropertyVisitor item) {
        if (item.getVisitorName() == null || item.getVisitorName().isBlank()) {
            return R.fail("访客姓名不能为空");
        }
        if (item.getHostName() == null || item.getHostName().isBlank()) {
            return R.fail("被访业主不能为空");
        }
        item.setId(null);
        item.setStatus(0);
        if (item.getVisitTime() == null) {
            item.setVisitTime(LocalDateTime.now());
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return visitorDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyVisitor item) {
        if (item.getId() == null) {
            return R.fail("访客记录ID不能为空");
        }
        if (item.getVisitorName() == null || item.getVisitorName().isBlank()) {
            return R.fail("访客姓名不能为空");
        }
        return visitorDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /** 登记离开 */
    @PostMapping("/{id}/leave")
    public R<Void> leave(@PathVariable Long id) {
        PropertyVisitor visitor = visitorDao.selectOneById(id);
        if (visitor == null) {
            return R.fail("访客记录不存在");
        }
        if (visitor.getStatus() != null && visitor.getStatus() == 1) {
            return R.fail("该访客已离开");
        }
        visitor.setStatus(1);
        visitor.setLeaveTime(LocalDateTime.now());
        return visitorDao.update(visitor) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return visitorDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
