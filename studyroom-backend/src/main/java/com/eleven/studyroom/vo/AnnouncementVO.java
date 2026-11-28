package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公告 VO（契约三章 AnnouncementVO，B38~B42；C 端 C18/C19 只返回已发布）。
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class AnnouncementVO {

    /** 公告 id */
    private Long id;

    /** 标题 */
    private String title;

    /** 正文 */
    private String content;

    /** 0 草稿 / 1 已发布 */
    private Integer publishStatus;

    /** 发布时间，草稿为 null */
    private LocalDateTime publishTime;

    /** 创建时间 */
    private LocalDateTime createTime;
}
