package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyComplaintDao;
import com.aladdin.system.property.dao.PropertyOwnerDao;
import com.aladdin.system.property.entity.PropertyComplaint;
import com.aladdin.system.property.entity.PropertyOwner;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 物业管理-投诉建议
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/complaint")
public class PropertyComplaintController {

    private final PropertyComplaintDao complaintDao;
    private final PropertyOwnerDao ownerDao;

    public PropertyComplaintController(PropertyComplaintDao complaintDao, PropertyOwnerDao ownerDao) {
        this.complaintDao = complaintDao;
        this.ownerDao = ownerDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyComplaint>> page(PageQuery pageQuery,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Integer status,
                                                @RequestParam(required = false) String type) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("complaint_no").like(keyword)
                    .or(new QueryColumn("title").like(keyword))
                    .or(new QueryColumn("owner_name").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (type != null && !type.isBlank()) {
            wrapper.and(new QueryColumn("type").eq(type));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyComplaint> page = complaintDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping
    public R<Void> create(@RequestBody PropertyComplaint item) {
        if (item.getTitle() == null || item.getTitle().isBlank()) {
            return R.fail("投诉标题不能为空");
        }
        item.setId(null);
        item.setComplaintNo(genNo());
        fillOwner(item);
        item.setStatus(0);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return complaintDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyComplaint item) {
        if (item.getId() == null) {
            return R.fail("投诉记录ID不能为空");
        }
        if (item.getTitle() == null || item.getTitle().isBlank()) {
            return R.fail("投诉标题不能为空");
        }
        fillOwner(item);
        return complaintDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /** 受理：待处理 -> 处理中 */
    @PostMapping("/{id}/accept")
    public R<Void> accept(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        PropertyComplaint complaint = complaintDao.selectOneById(id);
        if (complaint == null) {
            return R.fail("投诉记录不存在");
        }
        if (complaint.getStatus() == null || complaint.getStatus() != 0) {
            return R.fail("仅待处理记录可以受理");
        }
        String handler = body == null ? null : body.get("handler");
        complaint.setHandler(handler == null || handler.isBlank() ? "物业客服" : handler);
        complaint.setStatus(1);
        complaint.setHandleTime(LocalDateTime.now());
        return complaintDao.update(complaint) > 0 ? R.ok() : R.fail();
    }

    /** 处理完成并回复 */
    @PostMapping("/{id}/handle")
    public R<Void> handle(@PathVariable Long id, @RequestBody Map<String, String> body) {
        PropertyComplaint complaint = complaintDao.selectOneById(id);
        if (complaint == null) {
            return R.fail("投诉记录不存在");
        }
        if (complaint.getStatus() != null && complaint.getStatus() == 2) {
            return R.fail("该记录已处理");
        }
        String reply = body == null ? null : body.get("reply");
        if (reply == null || reply.isBlank()) {
            return R.fail("请填写处理结果");
        }
        complaint.setReply(reply);
        if (body.get("handler") != null && !body.get("handler").isBlank()) {
            complaint.setHandler(body.get("handler"));
        }
        complaint.setStatus(2);
        complaint.setHandleTime(LocalDateTime.now());
        return complaintDao.update(complaint) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return complaintDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private void fillOwner(PropertyComplaint item) {
        if (item.getOwnerId() == null) {
            return;
        }
        PropertyOwner owner = ownerDao.selectOneById(item.getOwnerId());
        if (owner == null) {
            return;
        }
        if (item.getOwnerName() == null || item.getOwnerName().isBlank()) {
            item.setOwnerName(owner.getName());
        }
        if (item.getPhone() == null || item.getPhone().isBlank()) {
            item.setPhone(owner.getPhone());
        }
        if (item.getBuildingName() == null || item.getBuildingName().isBlank()) {
            item.setBuildingName(owner.getBuildingName());
        }
        if (item.getRoomNo() == null || item.getRoomNo().isBlank()) {
            item.setRoomNo(owner.getRoomNo());
        }
    }

    private String genNo() {
        return "TS" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
