package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaAnnouncementDao;
import com.aladdin.system.oa.entity.OaAnnouncement;
import com.aladdin.system.support.SysUserHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 企业管理系统-公告通知
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/oa/announcement")
public class OaAnnouncementController {

    private final OaAnnouncementDao announcementDao;
    private final SysUserHelper userHelper;

    public OaAnnouncementController(OaAnnouncementDao announcementDao, SysUserHelper userHelper) {
        this.announcementDao = announcementDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<OaAnnouncement>> page(PageQuery pageQuery,
                                              @RequestParam(required = false) Integer status,
                                              @RequestParam(required = false) String type,
                                              @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (type != null && !type.isBlank()) {
            wrapper.and(new QueryColumn("type").eq(type));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("title").like(keyword));
        }
        wrapper.orderBy(new QueryColumn("top_flag"), false)
                .orderBy(new QueryColumn("publish_time"), false)
                .orderBy(new QueryColumn("id"), false);
        Page<OaAnnouncement> page = announcementDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<OaAnnouncement> detail(@PathVariable Long id) {
        OaAnnouncement item = announcementDao.selectOneById(id);
        if (item != null && item.getStatus() != null && item.getStatus() == 1) {
            item.setViewCount((item.getViewCount() == null ? 0 : item.getViewCount()) + 1);
            announcementDao.update(item);
        }
        return R.ok(item);
    }

    @PostMapping
    public R<Void> create(@RequestBody OaAnnouncement item) {
        item.setId(null);
        item.setPublisherId(userHelper.currentId());
        item.setPublisherName(userHelper.currentName());
        if (item.getStatus() == null) {
            item.setStatus(0);
        }
        if (item.getTopFlag() == null) {
            item.setTopFlag(0);
        }
        item.setViewCount(0);
        if (item.getStatus() == 1) {
            item.setPublishTime(LocalDateTime.now());
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return announcementDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody OaAnnouncement item) {
        if (item.getId() == null) {
            return R.fail("缺少公告ID");
        }
        OaAnnouncement db = announcementDao.selectOneById(item.getId());
        if (db == null) {
            return R.fail("公告不存在");
        }
        if (item.getStatus() != null && item.getStatus() == 1 && db.getPublishTime() == null) {
            item.setPublishTime(LocalDateTime.now());
        }
        return announcementDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /**
     * 发布公告：状态置为已发布并记录发布时间
     */
    @PostMapping("/publish/{id}")
    public R<Void> publish(@PathVariable Long id) {
        OaAnnouncement item = announcementDao.selectOneById(id);
        if (item == null) {
            return R.fail("公告不存在");
        }
        item.setStatus(1);
        item.setPublishTime(LocalDateTime.now());
        return announcementDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /**
     * 下线公告：状态置为已下线，保留历史数据
     */
    @PostMapping("/offline/{id}")
    public R<Void> offline(@PathVariable Long id) {
        OaAnnouncement item = announcementDao.selectOneById(id);
        if (item == null) {
            return R.fail("公告不存在");
        }
        item.setStatus(2);
        return announcementDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return announcementDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
