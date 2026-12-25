package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 统一收费中心-退款对账批次
 * 一个账期(可按渠道拆分)一个批次，明细开放→锁定→确认，锁定后不允许再导入/比对。
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_recon_batch")
public class PayReconBatch extends BaseEntity {

    /** 0开放 1已锁定 2已确认 */
    public static final int STATUS_OPEN = 0;
    public static final int STATUS_LOCKED = 1;
    public static final int STATUS_CONFIRMED = 2;

    private String batchNo;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodStart;
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate periodEnd;
    /** 空=全部渠道 */
    private String payWay;
    /** 0开放 1已锁定 2已确认 */
    private Integer status;
    private Integer internalCount;
    private BigDecimal internalAmount;
    private Integer channelCount;
    private BigDecimal channelAmount;
    private Integer matchedCount;
    private Integer diffCount;
    private Integer pendingDiffCount;
    private Long createBy;
    private String createName;
    private Long lockBy;
    private String lockName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime lockTime;
    private Long confirmBy;
    private String confirmName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime confirmTime;
    private String remark;

    public static String statusText(Integer status) {
        if (status == null) {
            return "";
        }
        switch (status) {
            case STATUS_OPEN:
                return "开放";
            case STATUS_LOCKED:
                return "已锁定";
            case STATUS_CONFIRMED:
                return "已确认";
            default:
                return "";
        }
    }
}
