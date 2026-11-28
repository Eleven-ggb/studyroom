package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 帖子点赞 post_like。
 *
 * <p>唯一键 uk_post_user(post_id, user_id) 是「真幂等」的基础：
 * 点赞用 {@code INSERT IGNORE}，只有 affectedRows=1 时才对 post.like_count +1；
 * 取消用 {@code DELETE}，只有 affectedRows=1 时才 -1。</p>
 */
@Data
@TableName("post_like")
public class PostLike {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 帖子 id【逻辑外键 → post.id，删帖时同事务显式删除】 */
    private Long postId;

    /** 用户 id */
    private Long userId;

    /** 点赞时间 */
    private LocalDateTime createTime;
}
