package com.aladdin.file.service;

import com.aladdin.file.util.FileUploadUtil;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件服务接口
 *
 * @author cles
 * @date 2026/06/12
 */
public interface FileService {

    /**
     * 上传文件
     *
     * @param file 文件
     * @return 文件上传结果
     */
    FileUploadUtil.FileUploadResult upload(MultipartFile file);

    /**
     * 删除文件(逻辑删除，仅标记元数据，不删除服务器物理文件)
     *
     * @param relativePath 文件相对路径
     */
    void delete(String relativePath);

    /**
     * 物理清理文件(仅管理员，删除服务器/对象存储上的真实文件)
     *
     * @param relativePath 文件相对路径
     */
    void purge(String relativePath);
}
