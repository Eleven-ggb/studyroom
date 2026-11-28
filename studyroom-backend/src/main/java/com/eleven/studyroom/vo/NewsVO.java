package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 资讯 VO（契约三章 NewsVO，B43~B47；C 端 C20/C21 只返回已发布）。
 *
 * <p>后台必须返回 {@code publishStatus}，否则运营无法区分草稿与已发布 ——
 * C 端 VO 需要剔除该字段（前端不应该根据它做任何判断，能查到就是已发布）。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class NewsVO {

    /** 资讯 id */
    private Long id;

    /** 标题 */
    private String title;

    /** 正文 */
    private String content;

    /** 封面 URL */
    private String coverImage;

    /** 0 草稿 / 1 已发布 */
    private Integer publishStatus;

    /** 发布时间，草稿为 null */
    private LocalDateTime publishTime;

    /** 阅读量 */
    private Integer viewCount;

    /** 创建时间 */
    private LocalDateTime createTime;
}
