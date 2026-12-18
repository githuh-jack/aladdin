package com.aladdin.system.train.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.train.dao.TrClassDao;
import com.aladdin.system.train.dao.TrCourseDao;
import com.aladdin.system.train.entity.TrClass;
import com.aladdin.system.train.entity.TrCourse;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

import static com.aladdin.system.train.entity.table.TrClassTableDef.TR_CLASS;
import static com.aladdin.system.train.entity.table.TrCourseTableDef.TR_COURSE;

/**
 * 培训系统-课程管理
 *
 * @author cles
 * @date 2026/12/15
 */
@RestController
@RequestMapping("/tr/course")
public class TrCourseController {

    private final TrCourseDao trCourseDao;
    private final TrClassDao trClassDao;
    private final TrAuthHelper auth;

    public TrCourseController(TrCourseDao trCourseDao, TrClassDao trClassDao, TrAuthHelper auth) {
        this.trCourseDao = trCourseDao;
        this.trClassDao = trClassDao;
        this.auth = auth;
    }

    @GetMapping("/page")
    public R<PageResult<TrCourse>> page(PageQuery pageQuery,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(TR_COURSE.NAME.like(keyword).or(TR_COURSE.CATEGORY.like(keyword)));
        }
        if (status != null) {
            wrapper.and(TR_COURSE.STATUS.eq(status));
        }
        wrapper.orderBy(TR_COURSE.ID, false);
        Page<TrCourse> page = trCourseDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/list")
    public R<List<TrCourse>> list(@RequestParam(required = false) Integer status) {
        auth.requireLogin();
        QueryWrapper wrapper = QueryWrapper.create();
        if (status != null) {
            wrapper.where(TR_COURSE.STATUS.eq(status));
        }
        wrapper.orderBy(TR_COURSE.ID, true);
        return R.ok(trCourseDao.selectListByQuery(wrapper));
    }

    @PostMapping
    public R<Void> save(@RequestBody TrCourse course) {
        auth.requireRole("teacher");
        if (course.getName() == null || course.getName().trim().isEmpty()) {
            return R.fail(GlobalErrorCode.BAD_REQUEST.getCode(), "课程名称不能为空");
        }
        course.setId(null);
        course.setName(course.getName().trim());
        course.setSys001(LocalDateTime.now());
        course.setSys005(1);
        if (course.getStatus() == null) {
            course.setStatus(1);
        }
        return trCourseDao.insert(course) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody TrCourse course) {
        auth.requireRole("teacher");
        if (course.getId() == null || trCourseDao.selectOneById(course.getId()) == null) {
            return R.fail(GlobalErrorCode.DATA_NOT_FOUND);
        }
        return trCourseDao.update(course) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        auth.requireRole("teacher");
        Long classes = trClassDao.selectCountByQuery(QueryWrapper.create().where(TR_CLASS.COURSE_ID.eq(id)));
        if (classes != null && classes > 0) {
            return R.fail(GlobalErrorCode.BUSINESS_ERROR.getCode(), "该课程下已有开班，不能删除");
        }
        return trCourseDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
