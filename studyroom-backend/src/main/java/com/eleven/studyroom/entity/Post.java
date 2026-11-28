package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 帖子 post。
 *
 * <p><b>物理删除</b>（无 is_deleted）：删帖时同事务级联删除 comment / postLike / viewRecord。</p>
 *
 * <p><b>images 是 JSON 列</b>，这里用 {@link JacksonTypeHandler} 直接映射成
 * {@code List<String>}，省去业务层手工解析。注意配套要求：
 * {@code @TableName(autoResultMap = true)}，否则查询结果不会走 TypeHandler。</p>
 *
 * <p>三个计数列必须原子更新（{@code UPDATE post SET like_count = like_count + 1}），
 * 严禁「查出来 +1 再写回」。</p>
 */
@Data
@TableName(value = "post", autoResultMap = true)
public class Post {

    /** 帖子 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 标题，≤100 字符 */
    private String title;

    /** 正文 */
    private String content;

    /** 帖子分类 id【逻辑外键 → post_category.id】 */
    private Long categoryId;

    /** 作者用户 id（身份来源取 JWT uid） */
    private Long authorId;

    /** 配图 URL 数组，≤9 项；NULL 表示无配图（JSON 列） */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> images;

    /** 阅读量，原子 +1 */
    private Integer viewCount;

    /** 点赞数，原子 ±1 */
    private Integer likeCount;

    /** 评论数，原子更新，恒等于现存评论数 */
    private Integer commentCount;

    /** 创建时间 */
    private LocalDateTime createTime;
}
