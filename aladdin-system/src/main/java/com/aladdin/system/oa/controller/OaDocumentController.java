package com.aladdin.system.oa.controller;

import com.aladdin.common.core.domain.PageQuery;
import com.aladdin.common.core.domain.PageResult;
import com.aladdin.common.core.domain.R;
import com.aladdin.system.oa.dao.OaDocumentDao;
import com.aladdin.system.oa.entity.OaDocument;
import com.aladdin.system.support.SysUserHelper;
import com.mybatisflex.core.paginate.Page;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 企业管理系统-文档知识库
 *
 * @author cles
 * @date 2026/11/27
 */
@RestController
@RequestMapping("/oa/document")
public class OaDocumentController {

    private final OaDocumentDao documentDao;
    private final SysUserHelper userHelper;

    public OaDocumentController(OaDocumentDao documentDao, SysUserHelper userHelper) {
        this.documentDao = documentDao;
        this.userHelper = userHelper;
    }

    @GetMapping("/page")
    public R<PageResult<OaDocument>> page(PageQuery pageQuery,
                                          @RequestParam(required = false) String category,
                                          @RequestParam(required = false) String keyword) {
        QueryWrapper wrapper = QueryWrapper.create();
        if (category != null && !category.isBlank()) {
            wrapper.and(new QueryColumn("category").like(category));
        }
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(new QueryColumn("name").like(keyword)
                    .or(new QueryColumn("content").like(keyword)));
        }
        wrapper.orderBy(new QueryColumn("id"), false);
        Page<OaDocument> page = documentDao.paginate(pageQuery.getPage(), pageQuery.getLimit(), wrapper);
        return R.ok(new PageResult<>(page.getPageNumber(), page.getPageSize(), page.getTotalRow(), page.getRecords()));
    }

    @GetMapping("/{id}")
    public R<OaDocument> detail(@PathVariable Long id) {
        OaDocument item = documentDao.selectOneById(id);
        if (item != null) {
            item.setDownloadCount((item.getDownloadCount() == null ? 0 : item.getDownloadCount()) + 1);
            documentDao.update(item);
        }
        return R.ok(item);
    }

    @PostMapping
    public R<Void> create(@RequestBody OaDocument item) {
        item.setId(null);
        item.setUploaderId(userHelper.currentId());
        item.setUploaderName(userHelper.currentName());
        if (item.getVersion() == null || item.getVersion().isBlank()) {
            item.setVersion("V1.0");
        }
        if (item.getStatus() == null) {
            item.setStatus(1);
        }
        item.setDownloadCount(0);
        item.setSys001(LocalDateTime.now());
        item.setSys005(1);
        return documentDao.insert(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/edit")
    public R<Void> edit(@RequestBody OaDocument item) {
        if (item.getId() == null) {
            return R.fail("缺少文档ID");
        }
        return documentDao.update(item) > 0 ? R.ok() : R.fail();
    }

    @PostMapping("/remove/{id}")
    public R<Void> remove(@PathVariable Long id) {
        return documentDao.deleteById(id) > 0 ? R.ok() : R.fail();
    }
}
