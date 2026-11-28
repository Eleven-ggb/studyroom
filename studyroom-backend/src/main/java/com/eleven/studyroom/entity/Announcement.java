package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 公告 announcement。
 *
 * <p>物理删除。publish_status：0 草稿 / 1 已发布，C 端<b>仅可见 1</b>；
 * 草稿被 C 端按 ID 查询时同样返回 4001（不泄漏存在性）。</p>
 */
@Data
@TableName("announcement")
public class Announcement {

    /** 公告 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 标题，≤200 字符 */
    private String title;

    /** 正文 */
    private String content;

    /** 0 草稿 / 1 已发布 */
    private Integer publishStatus;

    /** 发布时间，发布时写入；草稿为 null */
    private LocalDateTime publishTime;

    /** 创建时间 */
    private LocalDateTime createTime;
}
