package com.aladdin.file.service.impl;

import com.aladdin.common.core.exception.BusinessException;
import com.aladdin.common.core.exception.GlobalErrorCode;
import com.aladdin.common.security.service.LoginService;
import com.aladdin.file.config.FileProperties;
import com.aladdin.file.dao.SysFileDao;
import com.aladdin.file.entity.SysFile;
import com.aladdin.file.service.FileService;
import com.aladdin.file.util.FileUploadUtil;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;

/**
 * 文件服务实现，支持本地存储和MinIO切换
 * 删除为逻辑删除(仅标记sys_file.status=0)，服务器物理文件仅管理员可清理
 *
 * @author cles
 * @date 2026/06/12
 */
@Slf4j
@Service
public class FileServiceImpl implements FileService {

    /** 文件状态：正常 */
    private static final int STATUS_NORMAL = 1;

    private final FileProperties fileProperties;
    private final SysFileDao sysFileDao;
    private MinioClient minioClient;

    public FileServiceImpl(FileProperties fileProperties, SysFileDao sysFileDao) {
        this.fileProperties = fileProperties;
        this.sysFileDao = sysFileDao;
        if ("minio".equalsIgnoreCase(fileProperties.getStorageType())) {
            FileProperties.Minio minioConfig = fileProperties.getMinio();
            this.minioClient = MinioClient.builder()
                    .endpoint(minioConfig.getEndpoint())
                    .credentials(minioConfig.getAccessKey(), minioConfig.getSecretKey())
                    .build();
        }
    }

    @Override
    public FileUploadUtil.FileUploadResult upload(MultipartFile file) {
        FileUploadUtil.FileUploadResult result = "minio".equalsIgnoreCase(fileProperties.getStorageType())
                ? uploadToMinio(file) : uploadToLocal(file);
        saveMetadata(file, result);
        return result;
    }

    /**
     * 逻辑删除：只记录删除状态，不删除服务器上的物理文件
     */
    @Override
    public void delete(String relativePath) {
        validatePath(relativePath);
        int updated = sysFileDao.logicalDeleteByPath(relativePath);
        if (updated == 0) {
            log.info("未找到文件元数据，忽略逻辑删除: {}", relativePath);
        }
    }

    /**
     * 物理清理：仅管理员接口调用，删除服务器/对象存储上的真实文件
     */
    @Override
    public void purge(String relativePath) {
        validatePath(relativePath);
        if ("minio".equalsIgnoreCase(fileProperties.getStorageType())) {
            deleteFromMinio(relativePath);
        } else {
            deleteFromLocal(relativePath);
        }
        sysFileDao.markPurgedByPath(relativePath);
        log.info("管理员已物理清理文件: {}", relativePath);
    }

    private FileUploadUtil.FileUploadResult uploadToLocal(MultipartFile file) {
        FileUploadUtil.FileUploadResult result = FileUploadUtil.upload(file, fileProperties.getLocal().getPath(),
                fileProperties.getMaxSize(), fileProperties.getAllowedExtensions());
        result.setAbsolutePath(fileProperties.getLocal().getUrlPrefix() + "/" + result.getRelativePath());
        return result;
    }

    private FileUploadUtil.FileUploadResult uploadToMinio(MultipartFile file) {
        try {
            FileUploadUtil.FileUploadResult result = FileUploadUtil.upload(file,
                    System.getProperty("java.io.tmpdir"),
                    fileProperties.getMaxSize(), fileProperties.getAllowedExtensions());

            try (InputStream inputStream = file.getInputStream()) {
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(fileProperties.getMinio().getBucketName())
                        .object(result.getRelativePath())
                        .stream(inputStream, file.getSize(), -1)
                        .contentType(file.getContentType())
                        .build());
            }

            String url = fileProperties.getMinio().getEndpoint() + "/"
                    + fileProperties.getMinio().getBucketName() + "/"
                    + result.getRelativePath();
            result.setAbsolutePath(url);
            return result;
        } catch (Exception e) {
            log.error("MinIO上传失败: {}", e.getMessage(), e);
            throw new BusinessException(GlobalErrorCode.INTERNAL_ERROR, "文件上传失败");
        }
    }

    /**
     * 写文件元数据(上传成功即可用，元数据失败不影响文件本身)
     */
    private void saveMetadata(MultipartFile file, FileUploadUtil.FileUploadResult result) {
        try {
            SysFile metadata = new SysFile();
            metadata.setOriginalName(result.getOriginalName());
            metadata.setFileName(result.getFileName());
            metadata.setRelativePath(result.getRelativePath());
            metadata.setAbsolutePath(result.getAbsolutePath());
            metadata.setFileSize(result.getFileSize());
            metadata.setExtension(result.getExtension());
            metadata.setContentType(file.getContentType());
            metadata.setStorageType(fileProperties.getStorageType());
            metadata.setUploaderId(LoginService.getCurrentUserId());
            metadata.setUploaderName(LoginService.getCurrentUsername());
            metadata.setStatus(STATUS_NORMAL);
            metadata.setSys001(LocalDateTime.now());
            metadata.setSys005(1);
            sysFileDao.insert(metadata);
        } catch (Exception e) {
            log.warn("保存文件元数据失败: {}", e.getMessage());
        }
    }

    /**
     * 路径安全校验：禁止空路径、绝对路径与目录穿越
     */
    private void validatePath(String relativePath) {
        if (relativePath == null || relativePath.trim().isEmpty()) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "文件路径不能为空");
        }
        String path = relativePath.replace("\\", "/").trim();
        if (path.startsWith("/") || path.contains("..")) {
            throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "非法的文件路径");
        }
        if (!"minio".equalsIgnoreCase(fileProperties.getStorageType())) {
            Path base = Paths.get(fileProperties.getLocal().getPath()).toAbsolutePath().normalize();
            Path target = base.resolve(path).normalize();
            if (!target.startsWith(base)) {
                throw new BusinessException(GlobalErrorCode.BAD_REQUEST, "非法的文件路径");
            }
        }
    }

    private void deleteFromLocal(String relativePath) {
        try {
            java.nio.file.Path filePath = java.nio.file.Paths.get(fileProperties.getLocal().getPath(), relativePath);
            java.nio.file.Files.deleteIfExists(filePath);
        } catch (Exception e) {
            log.warn("本地文件删除失败: {}", e.getMessage());
        }
    }

    private void deleteFromMinio(String relativePath) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(fileProperties.getMinio().getBucketName())
                    .object(relativePath)
                    .build());
        } catch (Exception e) {
            log.warn("MinIO文件删除失败: {}", e.getMessage());
        }
    }
}
