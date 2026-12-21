package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 企业管理系统-资产操作记录
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_asset_record")
public class OaAssetRecord extends BaseEntity {

    private Long assetId;
    /** 领用 借用 归还 维修 报废 */
    private String action;
    private Long operatorId;
    private String operatorName;
    private String receiver;
    private String remark;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime actionTime;
}
