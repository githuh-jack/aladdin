package com.aladdin.biz.controller;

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
 * 后台图片上传(邮票/信纸等图片资源)
 * 上传成功后返回相对访问路径，图片读取接口加入安全白名单以便页面直接展示
 *
 * @author cles
 * @date 2026/11/26
 */
@RestController
@RequestMapping({"/upload", "/biz/upload"})
public class UploadController {

    /** 允许的图片扩展名 */
    private static final Set<String> IMAGE_EXTS = Set.of("jpg", "jpeg", "png", "gif", "webp", "bmp");
    /** 图片文件名白名单(防路径穿越) */
    private static final Pattern FILE_PATTERN = Pattern.compile("^[a-f0-9]{32}\\.(jpg|jpeg|png|gif|webp|bmp)$");
    private static final long MAX_SIZE = 5 * 1024 * 1024;

    @Value("${biz.image-dir:./uploads/image}")
    private String imageDir;

    /** 上传图片，返回 url(相对路径) 与 fileName */
    @PostMapping("/image")
    @PreAuthorize("hasAuthority('app:paperBoat:list') or hasRole('ROLE_admin')")
    public R<Map<String, String>> uploadImage(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "请选择图片文件");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "图片大小不能超过5MB");
        }
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        if (ext == null || !IMAGE_EXTS.contains(ext.toLowerCase())) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "仅支持 jpg/jpeg/png/gif/webp/bmp 图片");
        }
        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + ext.toLowerCase();
        try {
            Path dir = Paths.get(imageDir);
            Files.createDirectories(dir);
            Files.copy(file.getInputStream(), dir.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BusinessException(GlobalErrorCode.INTERNAL_ERROR, "图片保存失败");
        }
        Map<String, String> result = new LinkedHashMap<>();
        result.put("fileName", fileName);
        result.put("url", "/biz/upload/image/" + fileName);
        return R.ok(result);
    }

    /** 读取图片 */
    @GetMapping("/image/{fileName}")
    public ResponseEntity<FileSystemResource> image(@PathVariable("fileName") String fileName) {
        if (fileName == null || !FILE_PATTERN.matcher(fileName).matches()) {
            return ResponseEntity.badRequest().build();
        }
        Path path = Paths.get(imageDir, fileName);
        if (!Files.exists(path)) {
            return ResponseEntity.notFound().build();
        }
        String ext = fileName.substring(fileName.lastIndexOf('.') + 1);
        MediaType type = switch (ext) {
            case "png" -> MediaType.IMAGE_PNG;
            case "gif" -> MediaType.IMAGE_GIF;
            case "webp" -> MediaType.parseMediaType("image/webp");
            case "bmp" -> MediaType.parseMediaType("image/bmp");
            default -> MediaType.IMAGE_JPEG;
        };
        return ResponseEntity.ok().contentType(type).body(new FileSystemResource(path));
    }
}
