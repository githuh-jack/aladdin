package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyOwnerDao;
import com.aladdin.system.property.dao.PropertyRepairDao;
import com.aladdin.system.property.entity.PropertyOwner;
import com.aladdin.system.property.entity.PropertyRepair;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 物业管理-报修工单
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/repair")
public class PropertyRepairController {

    private final PropertyRepairDao repairDao;
    private final PropertyOwnerDao ownerDao;

    public PropertyRepairController(PropertyRepairDao repairDao, PropertyOwnerDao ownerDao) {
        this.repairDao = repairDao;
        this.ownerDao = ownerDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyRepair>> page(PageQuery pageQuery,
                                             @RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) Integer status,
                                             @RequestParam(required = false) String repairType) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("repair_no").like(keyword)
                    .or(new QueryColumn("title").like(keyword))
                    .or(new QueryColumn("owner_name").like(keyword))
                    .or(new QueryColumn("room_no").like(keyword)));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        if (repairType != null && !repairType.isBlank()) {
            wrapper.and(new QueryColumn("repair_type").eq(repairType));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyRepair> page = repairDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<PropertyRepair> detail(@PathVariable Long id) {
        PropertyRepair repair = repairDao.selectOneById(id);
        return repair == null ? R.fail("报修工单不存在") : R.ok(repair);
    }

    @PostMapping
    public R<Void> create(@RequestBody PropertyRepair item) {
        if (item.getTitle() == null || item.getTitle().isBlank()) {
            return R.fail("报修标题不能为空");
        }
        item.setId(null);
        item.setRepairNo(genNo("BX"));
        fillOwner(item);
        item.setStatus(0);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return repairDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyRepair item) {
        if (item.getId() == null) {
            return R.fail("报修工单ID不能为空");
        }
        if (item.getTitle() == null || item.getTitle().isBlank()) {
            return R.fail("报修标题不能为空");
        }
        fillOwner(item);
        return repairDao.update(item) > 0 ? R.ok() : R.fail();
    }

    /** 派单：待派单/处理中的工单可指定维修人 */
    @PostMapping("/{id}/assign")
    public R<Void> assign(@PathVariable Long id, @RequestBody Map<String, String> body) {
        PropertyRepair repair = repairDao.selectOneById(id);
        if (repair == null) {
            return R.fail("报修工单不存在");
        }
        if (repair.getStatus() == null || repair.getStatus() > 1) {
            return R.fail("当前工单状态不能派单");
        }
        String handler = body == null ? null : body.get("handler");
        if (handler == null || handler.isBlank()) {
            return R.fail("请填写维修人员");
        }
        repair.setHandler(handler);
        repair.setStatus(1);
        repair.setHandleTime(LocalDateTime.now());
        return repairDao.update(repair) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/{id}/complete")
    public R<Void> complete(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        PropertyRepair repair = repairDao.selectOneById(id);
        if (repair == null) {
            return R.fail("报修工单不存在");
        }
        if (repair.getStatus() == null || repair.getStatus() != 1) {
            return R.fail("仅处理中的工单可以完成");
        }
        if (body != null && body.get("remark") != null && !body.get("remark").isBlank()) {
            repair.setRemark(body.get("remark"));
        }
        repair.setStatus(2);
        repair.setFinishTime(LocalDateTime.now());
        return repairDao.update(repair) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/{id}/cancel")
    public R<Void> cancel(@PathVariable Long id) {
        PropertyRepair repair = repairDao.selectOneById(id);
        if (repair == null) {
            return R.fail("报修工单不存在");
        }
        if (repair.getStatus() == null || repair.getStatus() > 1) {
            return R.fail("当前工单状态不能取消");
        }
        repair.setStatus(3);
        repair.setFinishTime(LocalDateTime.now());
        return repairDao.update(repair) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return repairDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    private void fillOwner(PropertyRepair item) {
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

    private String genNo(String prefix) {
        return prefix + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
    }
}
