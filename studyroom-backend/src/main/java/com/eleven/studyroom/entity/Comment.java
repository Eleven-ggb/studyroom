package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论 comment。
 *
 * <p>物理删除；删评论时同事务对 post.comment_count -1，
 * 保证 comment_count 恒等于现存评论数。</p>
 */
@Data
@TableName("comment")
public class Comment {

    /** 评论 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 帖子 id【逻辑外键 → post.id】 */
    private Long postId;

    /** 评论内容，≤1000 字符 */
    private String content;

    /** 评论人用户 id */
    private Long authorId;

    /** 评论时间 */
    private LocalDateTime createTime;
}
