package com.aladdin.system.support;

import com.aladdin.common.core.domain.R;
import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 通用附件上传(文档/合同等)
 * 上传返回相对访问路径，读取接口加入安全白名单便于页面直接打开
 *
 * @author cles
 * @date 2026/12/01
 */
@RestController
@RequestMapping("/upload")
public class AttachmentController {

    private static final Set<String> ALLOWED_EXTS = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "bmp",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "csv", "zip", "rar", "7z");
    private static final Pattern FILE_PATTERN =
            Pattern.compile("^[a-f0-9]{32}\\.(jpg|jpeg|png|gif|webp|bmp|pdf|doc|docx|xls|xlsx|ppt|pptx|txt|csv|zip|rar|7z)$");
    private static final long MAX_SIZE = 5 * 1024 * 1024;

    @Value("${aladdin.upload.attachment-dir:./uploads/attachment}")
    private String attachmentDir;

    /** 上传附件，返回 fileName/url/originalName */
    @PostMapping
    @PreAuthorize("isAuthenticated() and !hasAuthority('ROLE_biz')")
    public R<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "请选择要上传的文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "文件大小不能超过5MB");
        }
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        if (ext == null || !ALLOWED_EXTS.contains(ext.toLowerCase())) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "不支持的文件类型");
        }
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext.toLowerCase();
        try {
            Path dir = Paths.get(attachmentDir);
            Files.createDirectories(dir);
            Files.copy(file.getInputStream(), dir.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BusinessException(GlobalErrorCode.INTERNAL_ERROR, "文件保存失败");
        }
        Map<String, String> result = new LinkedHashMap<>();
        result.put("fileName", fileName);
        result.put("originalName", file.getOriginalFilename());
        result.put("url", "/upload/file/" + fileName);
        return R.ok(result);
    }

    /** 读取附件 */
    @GetMapping("/file/{fileName}")
    public ResponseEntity<FileSystemResource> file(@PathVariable("fileName") String fileName) {
        if (fileName == null || !FILE_PATTERN.matcher(fileName).matches()) {
            return ResponseEntity.badRequest().build();
        }
        Path path = Paths.get(attachmentDir, fileName);
        if (!Files.exists(path)) {
            return ResponseEntity.notFound().build();
        }
        String ext = fileName.substring(fileName.lastIndexOf('.') + 1);
        MediaType type = switch (ext) {
            case "png" -> MediaType.IMAGE_PNG;
            case "gif" -> MediaType.IMAGE_GIF;
            case "webp" -> MediaType.parseMediaType("image/webp");
            case "bmp" -> MediaType.parseMediaType("image/bmp");
            case "jpg", "jpeg" -> MediaType.IMAGE_JPEG;
            case "pdf" -> MediaType.APPLICATION_PDF;
            case "txt", "csv" -> MediaType.TEXT_PLAIN;
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };
        return ResponseEntity.ok().contentType(type).body(new FileSystemResource(path));
    }
}
