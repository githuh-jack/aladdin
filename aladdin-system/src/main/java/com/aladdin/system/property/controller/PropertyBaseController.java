package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyBuildingDao;
import com.aladdin.system.property.dao.PropertyFeeDao;
import com.aladdin.system.property.dao.PropertyOwnerDao;
import com.aladdin.system.property.dao.PropertyProjectDao;
import com.aladdin.system.property.dao.PropertyRepairDao;
import com.aladdin.system.property.dao.PropertyRoomDao;
import com.aladdin.system.property.entity.PropertyBuilding;
import com.aladdin.system.property.entity.PropertyFee;
import com.aladdin.system.property.entity.PropertyOwner;
import com.aladdin.system.property.entity.PropertyProject;
import com.aladdin.system.property.entity.PropertyRepair;
import com.aladdin.system.property.entity.PropertyRoom;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 物业管理-楼栋/房屋/业主基础档案
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property")
public class PropertyBaseController {

    private final PropertyBuildingDao buildingDao;
    private final PropertyRoomDao roomDao;
    private final PropertyOwnerDao ownerDao;
    private final PropertyProjectDao projectDao;
    private final PropertyFeeDao feeDao;
    private final PropertyRepairDao repairDao;

    public PropertyBaseController(PropertyBuildingDao buildingDao, PropertyRoomDao roomDao,
                                  PropertyOwnerDao ownerDao, PropertyProjectDao projectDao,
                                  PropertyFeeDao feeDao, PropertyRepairDao repairDao) {
        this.buildingDao = buildingDao;
        this.roomDao = roomDao;
        this.ownerDao = ownerDao;
        this.projectDao = projectDao;
        this.feeDao = feeDao;
        this.repairDao = repairDao;
    }

    // ==================== 楼栋 ====================

    @GetMapping("/building/page")
    public R<PageResult<PropertyBuilding>> buildingPage(PageQuery pageQuery,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) Long projectId,
                                                        @RequestParam(required = false) String buildingType,
                                                        @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("code").like(keyword))
                    .or(new QueryColumn("address").like(keyword))
                    .or(new QueryColumn("project_name").like(keyword)));
        }
        if (projectId != null) {
            wrapper.and(new QueryColumn("project_id").eq(projectId));
        }
        if (buildingType != null && !buildingType.isBlank()) {
            wrapper.and(new QueryColumn("building_type").eq(buildingType));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyBuilding> page = buildingDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @PostMapping("/building")
    public R<Void> createBuilding(@RequestBody PropertyBuilding item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("楼栋名称不能为空");
        }
        if (item.getProjectId() == null) {
            return R.fail("请选择所属物业项目");
        }
        item.setId(null);
        fillBuildingProject(item);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        if (item.getBuildingType() == null || item.getBuildingType().isBlank()) {
            item.setBuildingType("住宅");
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return buildingDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/building/edit")
    public R<Void> editBuilding(@RequestBody PropertyBuilding item) {
        if (item.getId() == null) {
            return R.fail("楼栋ID不能为空");
        }
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("楼栋名称不能为空");
        }
        if (item.getProjectId() == null) {
            return R.fail("请选择所属物业项目");
        }
        fillBuildingProject(item);
        return buildingDao.update(item) > 0 ? R.ok() : R.fail();
    }

    private void fillBuildingProject(PropertyBuilding item) {
        if (item.getProjectId() == null) {
            return;
        }
        PropertyProject project = projectDao.selectOneById(item.getProjectId());
        item.setProjectName(project == null ? "" : project.getName());
    }

    @PostMapping("/building/remove/{id}")
    public R<Void> removeBuilding(@PathVariable Long id) {
        Long roomCount = roomDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_id").eq(id)));
        if (roomCount != null && roomCount > 0) {
            return R.fail("该楼栋下存在房屋，无法删除");
        }
        return buildingDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 房屋 ====================

    @GetMapping("/room/page")
    public R<PageResult<PropertyRoom>> roomPage(PageQuery pageQuery,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Long buildingId,
                                                @RequestParam(required = false) String projectName,
                                                @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("room_no").like(keyword)
                    .or(new QueryColumn("owner_name").like(keyword))
                    .or(new QueryColumn("building_name").like(keyword))
                    .or(new QueryColumn("project_name").like(keyword)));
        }
        if (buildingId != null) {
            wrapper.and(new QueryColumn("building_id").eq(buildingId));
        }
        if (projectName != null && !projectName.isBlank()) {
            wrapper.and(new QueryColumn("project_name").eq(projectName));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyRoom> page = roomDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 房屋档案详情：业主、账单、报修 */
    @GetMapping("/room/{id}")
    public R<Map<String, Object>> roomDetail(@PathVariable Long id) {
        PropertyRoom room = roomDao.selectOneById(id);
        if (room == null) {
            return R.fail("房屋不存在");
        }
        List<PropertyOwner> owners = ownerDao.selectListByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_id").eq(room.getBuildingId()))
                .and(new QueryColumn("room_no").eq(room.getRoomNo())));
        List<PropertyFee> fees = feeDao.selectListByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_name").eq(room.getBuildingName()))
                .and(new QueryColumn("room_no").eq(room.getRoomNo()))
                .orderBy(new QueryColumn("id"), false)
                .limit(20));
        List<PropertyRepair> repairs = repairDao.selectListByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_name").eq(room.getBuildingName()))
                .and(new QueryColumn("room_no").eq(room.getRoomNo()))
                .orderBy(new QueryColumn("id"), false)
                .limit(20));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", room);
        data.put("owners", owners);
        data.put("fees", fees);
        data.put("repairs", repairs);
        return R.ok(data);
    }

    @PostMapping("/room")
    public R<Void> createRoom(@RequestBody PropertyRoom item) {
        if (item.getBuildingId() == null) {
            return R.fail("请选择所属楼栋");
        }
        if (item.getRoomNo() == null || item.getRoomNo().isBlank()) {
            return R.fail("房号不能为空");
        }
        item.setId(null);
        PropertyBuilding building = buildingDao.selectOneById(item.getBuildingId());
        item.setBuildingName(building == null ? "" : building.getName());
        item.setProjectName(building == null ? "" : building.getProjectName());
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return roomDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/room/edit")
    public R<Void> editRoom(@RequestBody PropertyRoom item) {
        if (item.getId() == null) {
            return R.fail("房屋ID不能为空");
        }
        if (item.getBuildingId() == null) {
            return R.fail("请选择所属楼栋");
        }
        if (item.getRoomNo() == null || item.getRoomNo().isBlank()) {
            return R.fail("房号不能为空");
        }
        PropertyBuilding building = buildingDao.selectOneById(item.getBuildingId());
        item.setBuildingName(building == null ? "" : building.getName());
        item.setProjectName(building == null ? "" : building.getProjectName());
        return roomDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/room/remove/{id}")
    public R<Void> removeRoom(@PathVariable Long id) {
        PropertyRoom room = roomDao.selectOneById(id);
        if (room == null) {
            return R.fail("房屋不存在");
        }
        Long ownerCount = ownerDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_id").eq(room.getBuildingId()))
                .and(new QueryColumn("room_no").eq(room.getRoomNo())));
        if (ownerCount != null && ownerCount > 0) {
            return R.fail("该房屋存在业主档案，请先删除业主");
        }
        Long feeCount = feeDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("room_no").eq(room.getRoomNo()))
                .and(new QueryColumn("building_name").eq(room.getBuildingName())));
        if (feeCount != null && feeCount > 0) {
            return R.fail("该房屋存在费用账单，无法删除");
        }
        return roomDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }

    // ==================== 业主 ====================

    @GetMapping("/owner/page")
    public R<PageResult<PropertyOwner>> ownerPage(PageQuery pageQuery,
                                                  @RequestParam(required = false) String keyword,
                                                  @RequestParam(required = false) String projectName,
                                                  @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("phone").like(keyword))
                    .or(new QueryColumn("room_no").like(keyword))
                    .or(new QueryColumn("company").like(keyword))
                    .or(new QueryColumn("project_name").like(keyword)));
        }
        if (projectName != null && !projectName.isBlank()) {
            wrapper.and(new QueryColumn("project_name").eq(projectName));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyOwner> page = ownerDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 业主档案详情：名下房屋、账单、报修 */
    @GetMapping("/owner/{id}")
    public R<Map<String, Object>> ownerDetail(@PathVariable Long id) {
        PropertyOwner owner = ownerDao.selectOneById(id);
        if (owner == null) {
            return R.fail("业主不存在");
        }
        List<PropertyFee> fees = feeDao.selectListByQuery(QueryWrapper.create()
                .and(new QueryColumn("owner_id").eq(id))
                .orderBy(new QueryColumn("id"), false)
                .limit(20));
        List<PropertyRepair> repairs = repairDao.selectListByQuery(QueryWrapper.create()
                .and(new QueryColumn("owner_id").eq(id))
                .orderBy(new QueryColumn("id"), false)
                .limit(20));
        List<PropertyRoom> rooms = owner.getBuildingId() == null ? List.of()
                : roomDao.selectListByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_id").eq(owner.getBuildingId()))
                .and(new QueryColumn("room_no").eq(owner.getRoomNo())));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", owner);
        data.put("rooms", rooms);
        data.put("fees", fees);
        data.put("repairs", repairs);
        return R.ok(data);
    }

    @PostMapping("/owner")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> createOwner(@RequestBody PropertyOwner item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("业主姓名不能为空");
        }
        if (item.getPhone() == null || item.getPhone().isBlank()) {
            return R.fail("联系电话不能为空");
        }
        item.setId(null);
        if (item.getBuildingId() != null) {
            PropertyBuilding building = buildingDao.selectOneById(item.getBuildingId());
            item.setBuildingName(building == null ? "" : building.getName());
            item.setProjectName(building == null ? "" : building.getProjectName());
        }
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        if (ownerDao.insert(item) <= 0) {
            return R.fail();
        }
        occupyRoom(item);
        return R.ok();
    }

    @PostMapping("/owner/edit")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> editOwner(@RequestBody PropertyOwner item) {
        if (item.getId() == null) {
            return R.fail("业主ID不能为空");
        }
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("业主姓名不能为空");
        }
        PropertyOwner old = ownerDao.selectOneById(item.getId());
        if (old == null) {
            return R.fail("业主不存在");
        }
        if (item.getBuildingId() == null) {
            item.setBuildingId(old.getBuildingId());
        }
        if (item.getRoomNo() == null) {
            item.setRoomNo(old.getRoomNo());
        }
        if (item.getBuildingId() != null) {
            PropertyBuilding building = buildingDao.selectOneById(item.getBuildingId());
            item.setBuildingName(building == null ? "" : building.getName());
            item.setProjectName(building == null ? "" : building.getProjectName());
        }
        boolean roomChanged = !Objects.equals(old.getBuildingId(), item.getBuildingId())
                || !Objects.equals(old.getRoomNo(), item.getRoomNo());
        if (ownerDao.update(item) <= 0) {
            return R.fail();
        }
        if (roomChanged) {
            releaseRoom(old.getBuildingId(), old.getRoomNo());
        }
        occupyRoom(item);
        return R.ok();
    }

    @PostMapping("/owner/remove/{id}")
    @Transactional(rollbackFor = Exception.class)
    public R<Void> removeOwner(@PathVariable Long id) {
        PropertyOwner owner = ownerDao.selectOneById(id);
        if (owner == null) {
            return R.fail("业主不存在");
        }
        Long feeCount = feeDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("owner_id").eq(id)));
        if (feeCount != null && feeCount > 0) {
            return R.fail("该业主存在费用账单，无法删除");
        }
        if (ownerDao.deleteById(id) <= 0) {
            return R.fail();
        }
        releaseRoom(owner.getBuildingId(), owner.getRoomNo());
        return R.ok();
    }

    private void occupyRoom(PropertyOwner owner) {
        PropertyRoom room = findRoom(owner.getBuildingId(), owner.getRoomNo());
        if (room == null) {
            return;
        }
        room.setStatus(2);
        room.setOwnerName(owner.getCompany() != null && !owner.getCompany().isBlank()
                ? owner.getCompany() : owner.getName());
        roomDao.update(room);
    }

    private void releaseRoom(Long buildingId, String roomNo) {
        if (buildingId == null || roomNo == null || roomNo.isBlank()) {
            return;
        }
        Long otherCount = ownerDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_id").eq(buildingId))
                .and(new QueryColumn("room_no").eq(roomNo))
                .and(new QueryColumn("status").eq(1)));
        if (otherCount != null && otherCount > 0) {
            return;
        }
        PropertyRoom room = findRoom(buildingId, roomNo);
        if (room != null) {
            room.setStatus(1);
            room.setOwnerName("");
            roomDao.update(room);
        }
    }

    private PropertyRoom findRoom(Long buildingId, String roomNo) {
        if (buildingId == null || roomNo == null || roomNo.isBlank()) {
            return null;
        }
        return roomDao.selectOneByQuery(QueryWrapper.create()
                .and(new QueryColumn("building_id").eq(buildingId))
                .and(new QueryColumn("room_no").eq(roomNo))
                .limit(1));
    }

    // ==================== 下拉选项 ====================

    @GetMapping("/options")
    public R<Map<String, Object>> options() {
        Map<String, Object> data = new LinkedHashMap<>();
        List<PropertyBuilding> buildings = buildingDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("name"), true));
        List<PropertyRoom> rooms = roomDao.selectListByQuery(QueryWrapper.create()
                .orderBy(new QueryColumn("building_name"), true)
                .orderBy(new QueryColumn("room_no"), true));
        List<PropertyOwner> owners = ownerDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("name"), true));
        List<PropertyProject> projects = projectDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("id"), true));
        data.put("buildings", buildings);
        data.put("rooms", rooms);
        data.put("owners", owners);
        data.put("projects", projects);
        return R.ok(data);
    }
}
