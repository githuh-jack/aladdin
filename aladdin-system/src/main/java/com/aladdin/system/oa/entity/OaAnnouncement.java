package com.aladdin.system.oa.entity;

import com.aladdin.common.core.domain.BaseEntity;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.mybatisflex.annotation.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 企业管理系统-公告通知
 *
 * @author cles
 * @date 2026/11/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Table("oa_announcement")
public class OaAnnouncement extends BaseEntity {

    private String title;
    /** notice通知 announcement公告 news新闻 */
    private String type;
    private String content;
    private Long publisherId;
    private String publisherName;
    /** 0草稿 1已发布 2已下线 */
    private Integer status;
    private Integer topFlag;
    private Integer viewCount;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private LocalDateTime publishTime;
}
