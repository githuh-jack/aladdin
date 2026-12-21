package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaScheduleDao;
import com.aladdin.system.oa.entity.OaSchedule;
import com.aladdin.system.support.SysUserHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 企业管理系统-日程
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/oa/schedule")
public class OaScheduleController {

    private final OaScheduleDao scheduleDao;
    private final SysUserHelper userHelper;

    public OaScheduleController(OaScheduleDao scheduleDao, SysUserHelper userHelper) {
        this.scheduleDao = scheduleDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<OaSchedule>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) Integer status,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) Boolean mine) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("title").like(keyword)
                    .or(new QueryColumn("content").like(keyword)));
        }
        if (Boolean.TRUE.equals(mine)) {
            wrapper.and(new QueryColumn("user_id").eq(userHelper.currentId()));
        }
        wrapper.orderBy(new QueryColumn("start_time"), false);
        Page<OaSchedule> page = scheduleDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    public R<Void> create(@RequestBody OaSchedule item) {
        item.setId(null);
        item.setUserId(userHelper.currentId());
        item.setUserName(userHelper.currentName());
        if (item.getStatus() == null) {
            item.setStatus(0);
        }
        if (item.getRemindFlag() == null) {
            item.setRemindFlag(0);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return scheduleDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody OaSchedule item) {
        if (item.getId() == null) {
            return R.fail("缺少日程ID");
        }
        return scheduleDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/complete/{id}")
    public R<Void> complete(@PathVariable Long id) {
        OaSchedule item = scheduleDao.selectOneById(id);
        if (item == null) {
            return R.fail("日程不存在");
        }
        item.setStatus(2);
        return scheduleDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return scheduleDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
