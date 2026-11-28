package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * C 端资讯视图（C20 列表 / C21 详情）。
 *
 * <p>说明同 {@link AnnouncementPublicVO}：C 端不下发 {@code publishStatus}，
 * 用独立视图类比「把 B 端字段置 null 再返回」更不容易出错。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class NewsPublicVO {

    private Long id;
    private String title;
    private String content;
    private String coverImage;
    /** 发布时间（C 端只会看到已发布数据，所以必有值） */
    private LocalDateTime publishTime;
    /** 阅读量（详情页按当日首次访问 +1） */
    private Integer viewCount;
    private LocalDateTime createTime;
}
