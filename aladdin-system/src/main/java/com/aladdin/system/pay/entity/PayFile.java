package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 统一收费中心-凭证文件(支付截图/支出票据)
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_file")
public class PayFile extends BaseEntity {

    private String fileName;
    private String contentType;
    private Integer fileSize;
    /** 文件内容(二进制) */
    private byte[] content;
    private Long uploaderId;
    private String uploaderDomain;
    private String remark;
}
