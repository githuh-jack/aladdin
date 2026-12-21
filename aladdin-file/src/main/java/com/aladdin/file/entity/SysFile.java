package com.aladdin.file.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 文件元数据
 * 删除为逻辑删除(status=0)，服务器上的物理文件仅管理员可清理
 *
 * @author cles
 * @date 2026/11/29
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("sys_file")
public class SysFile extends BaseEntity {

    /** 原始文件名 */
    private String originalName;
    /** 存储文件名 */
    private String fileName;
    /** 相对路径(逻辑删除/物理清理依据) */
    private String relativePath;
    /** 访问地址 */
    private String absolutePath;
    /** 文件大小(字节) */
    private Long fileSize;
    /** 扩展名 */
    private String extension;
    /** MIME类型 */
    private String contentType;
    /** 存储类型 local/minio */
    private String storageType;
    /** 上传人ID */
    private Long uploaderId;
    /** 上传人 */
    private String uploaderName;
    /** 状态 1正常 0已逻辑删除 -1已物理清理 */
    private Integer status;
}
