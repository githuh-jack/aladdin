package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 企业管理系统-文档知识库
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_document")
public class OaDocument extends BaseEntity {

    private String name;
    private String category;
    private String version;
    private String content;
    private String fileUrl;
    private Long uploaderId;
    private String uploaderName;
    private Integer downloadCount;
    /** 0停用 1正常 */
    private Integer status;
}
