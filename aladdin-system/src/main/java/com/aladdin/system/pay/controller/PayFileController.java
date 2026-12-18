package com.aladdin.system.pay.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.system.pay.dao.PayExpenseDao;
import com.aladdin.system.pay.dao.PayFileDao;
import com.aladdin.system.pay.dao.PayOrderDao;
import com.aladdin.system.pay.entity.PayFile;
import com.aladdin.system.pay.service.PayAuthHelper;
import com.mybatisflex.core.query.QueryColumn;
import com.mybatisflex.core.query.QueryWrapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一收费中心-凭证文件(支付截图/支出票据)
 * 文件存放数据库，下载需登录且校验权限或归属，避免凭证外泄。
 *
 * @author cles
 * @date 2026/12/17
 */
@RestController
@RequestMapping("/pay/file")
public class PayFileController {

    private static final long MAX_SIZE = 5 * 1024 * 1024L;

    private final PayFileDao fileDao;
    private final PayOrderDao orderDao;
    private final PayExpenseDao expenseDao;
    private final PayAuthHelper auth;

    public PayFileController(PayFileDao fileDao, PayOrderDao orderDao,
                             PayExpenseDao expenseDao, PayAuthHelper auth) {
        this.fileDao = fileDao;
        this.orderDao = orderDao;
        this.expenseDao = expenseDao;
        this.auth = auth;
    }

    @PostMapping("/upload")
    public R<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) throws Exception {
        PayAuthHelper.PayUser user = auth.current();
        if (!(user.sysUser || user.admin || user.finance || auth.hasAnyPermission())) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "无凭证上传权限");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "请选择上传文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "文件不能超过5MB");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType();
        if (!contentType.startsWith("image/") && !"application/pdf".equals(contentType)) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST.getCode(), "仅支持图片或PDF凭证");
        }
        PayFile entity = new PayFile();
        entity.setFileName(file.getOriginalFilename());
        entity.setContentType(contentType);
        entity.setFileSize((int) file.getSize());
        entity.setContent(file.getBytes());
        entity.setUploaderId(user.id);
        entity.setUploaderDomain(user.domain);
        entity.setSys001(LocalDateTime.now());
        entity.setSys005(1);
        fileDao.insert(entity);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", entity.getId());
        data.put("fileName", entity.getFileName());
        data.put("fileSize", entity.getFileSize());
        return R.ok(data);
    }

    @GetMapping("/{id}")
    public void download(@PathVariable Long id, javax.servlet.http.HttpServletResponse response) throws java.io.IOException {
        PayAuthHelper.PayUser user = auth.current();
        PayFile file = fileDao.selectOneById(id);
        if (file == null) {
            throw new BusinessException(GlobalErrorCode.DATA_NOT_FOUND.getCode(), "凭证不存在");
        }
        boolean allowed = user.sysUser || user.admin || user.finance || auth.hasAnyPermission()
                || isOwner(id, user.id);
        if (!allowed) {
            throw new BusinessException(GlobalErrorCode.FORBIDDEN.getCode(), "无权查看该凭证");
        }
        response.setContentType(file.getContentType() == null
                ? "application/octet-stream" : file.getContentType());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "inline");
        byte[] content = file.getContent() == null ? new byte[0] : file.getContent();
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

    private boolean isOwner(Long fileId, Long userId) {
        Long orders = orderDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("screenshot_file_id").eq(fileId))
                .and(new QueryColumn("user_id").eq(userId)));
        if (orders != null && orders > 0) {
            return true;
        }
        Long expenses = expenseDao.selectCountByQuery(QueryWrapper.create()
                .where(new QueryColumn("voucher_file_id").eq(fileId))
                .and(new QueryColumn("operator_id").eq(userId)));
        return expenses != null && expenses > 0;
    }
}
