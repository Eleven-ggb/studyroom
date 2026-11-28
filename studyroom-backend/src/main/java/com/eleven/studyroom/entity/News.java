package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 资讯 news。
 *
 * <p>物理删除。publish_status：0 草稿 / 1 已发布，C 端仅可见 1。
 * 默认排序 publishTime，可切 viewCount（首页热门）。</p>
 */
@Data
@TableName("news")
public class News {

    /** 资讯 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 标题，≤200 字符 */
    private String title;

    /** 正文 */
    private String content;

    /** 封面 URL */
    private String coverImage;

    /** 0 草稿 / 1 已发布 */
    private Integer publishStatus;

    /** 发布时间，发布时写入 */
    private LocalDateTime publishTime;

    /** 阅读量，原子 +1（按 view_record 去重） */
    private Integer viewCount;

    /** 创建时间 */
    private LocalDateTime createTime;
}
