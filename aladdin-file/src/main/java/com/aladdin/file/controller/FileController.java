package com.aladdin.file.controller;

import com.aladdin.common.core.domain.R;
import com.aladdin.file.service.FileService;
import com.aladdin.file.util.FileUploadUtil;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传控制器
 * 删除为逻辑删除；服务器物理文件仅管理员可通过清理接口删除
 *
 * @author cles
 * @date 2026/06/12
 */
@RestController
@RequestMapping("/file")
public class FileController {

    private final FileService fileService;

    public FileController(FileService fileService) {
        this.fileService = fileService;
    }

    /** 上传文件（需登录，扩展名白名单与大小限制由 FileUploadUtil 校验） */
    @PostMapping("/upload")
    @PreAuthorize("isAuthenticated()")
    public R<FileUploadUtil.FileUploadResult> upload(@RequestParam("file") MultipartFile file) {
        return R.ok(fileService.upload(file));
    }

    /** 删除文件(逻辑删除，服务器文件保留) */
    @DeleteMapping("/delete")
    @PreAuthorize("isAuthenticated() and !hasAuthority('ROLE_biz')")
    public R<Void> delete(@RequestParam("path") String relativePath) {
        fileService.delete(relativePath);
        return R.ok();
    }

    /** 物理清理文件(仅管理员) */
    @DeleteMapping("/purge")
    @PreAuthorize("hasAuthority('ROLE_admin')")
    public R<Void> purge(@RequestParam("path") String relativePath) {
        fileService.purge(relativePath);
        return R.ok();
    }
}
