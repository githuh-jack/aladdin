package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyAccessRecordDao;
import com.aladdin.system.property.entity.PropertyAccessRecord;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 物业管理-门禁进出记录
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/access")
public class PropertyAccessController {

    private final PropertyAccessRecordDao accessDao;

    public PropertyAccessController(PropertyAccessRecordDao accessDao) {
        this.accessDao = accessDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyAccessRecord>> page(PageQuery pageQuery,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) String direction,
                                                    @RequestParam(required = false) String method,
                                                    @RequestParam(required = false) String date) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("person_name").like(keyword)
                    .or(new QueryColumn("room_no").like(keyword))
                    .or(new QueryColumn("device_name").like(keyword)));
        }
        if (direction != null && !direction.isBlank()) {
            wrapper.and(new QueryColumn("direction").eq(direction));
        }
        if (method != null && !method.isBlank()) {
            wrapper.and(new QueryColumn("method").eq(method));
        }
        if (date != null && !date.isBlank()) {
            wrapper.and(new QueryColumn("access_time").like(date));
        }
        wrapper.orderBy(new QueryColumn("access_time"), false).orderBy(new QueryColumn("id"), false);
        Page<PropertyAccessRecord> page = accessDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    public R<Void> create(@RequestBody PropertyAccessRecord item) {
        if (item.getPersonName() == null || item.getPersonName().isBlank()) {
            return R.fail("通行人员不能为空");
        }
        item.setId(null);
        if (item.getAccessTime() == null) {
            item.setAccessTime(LocalDateTime.now());
        }
        if (item.getDirection() == null || item.getDirection().isBlank()) {
            item.setDirection("进入");
        }
        if (item.getMethod() == null || item.getMethod().isBlank()) {
            item.setMethod("人脸");
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return accessDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyAccessRecord item) {
        if (item.getId() == null) {
            return R.fail("记录ID不能为空");
        }
        return accessDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return accessDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
