package com.aladdin.system.pay.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 统一收费中心-支付配置
 *
 * @author cles
 * @date 2026/12/17
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("pay_config")
public class PayConfig extends BaseEntity {

    private String configKey;
    private String configValue;
    private String remark;
}
