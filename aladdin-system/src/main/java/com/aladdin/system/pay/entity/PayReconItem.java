package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 统一收费中心-退款对账差异明细
 * 只落差异(一致的行不落库，仅在批次上记 matched_count)，差异金额 = 内部金额 - 渠道金额。
 *
 * @author cles
 * @date 2026/12/24
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_recon_item")
public class PayReconItem extends BaseEntity {

    /** 差异类型：1内部有渠道无 2渠道有内部无 3金额不符 */
    public static final int DIFF_INTERNAL_ONLY = 1;
    public static final int DIFF_CHANNEL_ONLY = 2;
    public static final int DIFF_AMOUNT = 3;

    /** 处理状态：0未处理 1已补记 2已忽略 */
    public static final int HANDLE_PENDING = 0;
    public static final int HANDLE_SUPPLEMENT = 1;
    public static final int HANDLE_IGNORED = 2;

    private Long batchId;
    /** 1内部有渠道无 2渠道有内部无 3金额不符 */
    private Integer diffType;
    private Long refundId;
    private Long paymentId;
    private String refundNo;
    private String channelRefundNo;
    private String orderNo;
    private String payWay;
    private BigDecimal internalAmount;
    private BigDecimal channelAmount;
    /** 内部金额 - 渠道金额 */
    private BigDecimal diffAmount;
    private Integer channelStatus;
    /** 0未处理 1已补记 2已忽略 */
    private Integer handleStatus;
    private Long handleBy;
    private String handleName;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime handleTime;
    private String handleRemark;
    private String remark;

    public static String diffTypeText(Integer diffType) {
        if (diffType == null) {
            return "";
        }
        switch (diffType) {
            case DIFF_INTERNAL_ONLY:
                return "内部有渠道无";
            case DIFF_CHANNEL_ONLY:
                return "渠道有内部无";
            case DIFF_AMOUNT:
                return "金额不符";
            default:
                return "";
        }
    }

    public static String handleStatusText(Integer handleStatus) {
        if (handleStatus == null) {
            return "";
        }
        switch (handleStatus) {
            case HANDLE_PENDING:
                return "未处理";
            case HANDLE_SUPPLEMENT:
                return "已补记";
            case HANDLE_IGNORED:
                return "已忽略";
            default:
                return "";
        }
    }
}
