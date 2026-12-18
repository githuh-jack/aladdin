package com.aladdin.system.edu.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 教学域-消息通知(成绩/培训共用，domain 隔离)
 *
 * @author cles
 * @date 2026/12/15
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("edu_message")
public class EduMessage extends BaseEntity {

    /** gs成绩系统 / tr培训系统 */
    private String domain;
    private Long senderId;
    private String senderName;
    /** 0=广播 */
    private Long receiverId;
    /** 广播到角色，空=不限 */
    private String receiverRole;
    /** 广播到班级，空=不限 */
    private Long classId;
    /** notice通知 leave留言 chat私信 */
    private String msgType;
    private String title;
    private String content;
    private String bizType;
    private Long bizId;
    private Integer status;

    @Column(ignore = true)
    private Boolean readFlag;
}
