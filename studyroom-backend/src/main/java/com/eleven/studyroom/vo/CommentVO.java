package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论 VO（契约三章 CommentVO，B30 后台列表）。
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class CommentVO {

    /** 评论 id */
    private Long id;

    /** 所属帖子 id */
    private Long postId;

    /** 评论内容 */
    private String content;

    /** 评论人 id */
    private Long authorId;

    /**
     * 评论人账号名（{@code user.username}），由 {@code UserNameResolver} 回填。
     * 用户不存在时为 null，前端回落显示 authorId。
     */
    private String authorName;

    /** 评论时间 */
    private LocalDateTime createTime;
}
