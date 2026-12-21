package com.aladdin.system.property.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.property.dao.PropertyBuildingDao;
import com.aladdin.system.property.dao.PropertyOwnerDao;
import com.aladdin.system.property.dao.PropertyProjectDao;
import com.aladdin.system.property.dao.PropertyRoomDao;
import com.aladdin.system.property.entity.PropertyBuilding;
import com.aladdin.system.property.entity.PropertyProject;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 物业管理-物业项目
 *
 * @author cles
 * @date 2026/11/30
 */
@RestController
@RequestMapping("/property/project")
public class PropertyProjectController {

    private final PropertyProjectDao projectDao;
    private final PropertyBuildingDao buildingDao;
    private final PropertyRoomDao roomDao;
    private final PropertyOwnerDao ownerDao;

    public PropertyProjectController(PropertyProjectDao projectDao, PropertyBuildingDao buildingDao,
                                     PropertyRoomDao roomDao, PropertyOwnerDao ownerDao) {
        this.projectDao = projectDao;
        this.buildingDao = buildingDao;
        this.roomDao = roomDao;
        this.ownerDao = ownerDao;
    }

    @GetMapping("/page")
    public R<PageResult<PropertyProject>> page(PageQuery pageQuery,
                                               @RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String projectType,
                                               @RequestParam(required = false) Integer status) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("code").like(keyword))
                    .or(new QueryColumn("address").like(keyword))
                    .or(new QueryColumn("manager").like(keyword)));
        }
        if (projectType != null && !projectType.isBlank()) {
            wrapper.and(new QueryColumn("project_type").eq(projectType));
        }
        if (status != null) {
            wrapper.and(new QueryColumn("status").eq(status));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<PropertyProject> page = projectDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    /** 项目档案详情：楼栋、房屋与业主数量、入住情况 */
    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        PropertyProject project = projectDao.selectOneById(id);
        if (project == null) {
            return R.fail("项目不存在");
        }
        List<PropertyBuilding> buildings = buildingDao.selectListByQuery(QueryWrapper.create()
                .and(new QueryColumn("project_id").eq(id))
                .orderBy(new QueryColumn("id"), true));
        long roomCount = roomDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("project_name").eq(project.getName())));
        long occupiedCount = roomDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("project_name").eq(project.getName()))
                .and(new QueryColumn("status").eq(2)));
        long ownerCount = ownerDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("project_name").eq(project.getName()))
                .and(new QueryColumn("status").eq(1)));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("record", project);
        data.put("buildings", buildings);
        data.put("roomCount", roomCount);
        data.put("occupiedCount", occupiedCount);
        data.put("vacantCount", roomCount - occupiedCount);
        data.put("ownerCount", ownerCount);
        return R.ok(data);
    }

    @GetMapping("/list")
    public R<List<PropertyProject>> list() {
        return R.ok(projectDao.selectListByQuery(QueryWrapper.create()
                .where(new QueryColumn("status").eq(1))
                .orderBy(new QueryColumn("id"), true)));
    }

    @PostMapping
    public R<Void> create(@RequestBody PropertyProject item) {
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("项目名称不能为空");
        }
        item.setId(null);
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return projectDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody PropertyProject item) {
        if (item.getId() == null) {
            return R.fail("项目ID不能为空");
        }
        if (item.getName() == null || item.getName().isBlank()) {
            return R.fail("项目名称不能为空");
        }
        return projectDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        Long buildingCount = buildingDao.selectCountByQuery(QueryWrapper.create()
                .and(new QueryColumn("project_id").eq(id)));
        if (buildingCount != null && buildingCount > 0) {
            return R.fail("该项目下存在楼栋，无法删除");
        }
        return projectDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
