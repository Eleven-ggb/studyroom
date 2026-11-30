package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 帖子 VO（契约三章 PostVO，B28 后台列表；C 端帖子流后续共用）。
 *
 * <p>{@code liked} 在后台列表恒为 false —— 后台是内容审核视角，不存在「当前管理员点赞过没有」
 * 这个概念。保留该字段是为了与 C 端响应结构一致，前端可以复用同一个渲染组件。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class PostVO {

    /** 帖子 id */
    private Long id;

    /** 标题（≤100） */
    private String title;

    /** 正文 */
    private String content;

    /** 分类 id */
    private Long categoryId;

    /** 作者 id */
    private Long authorId;

    /**
     * 作者账号名（{@code user.username}）。
     *
     * <p>由 {@code UserNameResolver} 从 authorId 回填，不是内容表的列 ——
     * 内容表不冗余用户名，改名时不会出现「帖子里的旧名字」。
     * 作者已被清理时可能为 null，前端回落显示 authorId。</p>
     */
    private String authorName;

    /** 配图 URL 数组，无配图为空数组 */
    private List<String> images;

    /** 阅读量 */
    private Integer viewCount;

    /** 点赞数 */
    private Integer likeCount;

    /** 评论数 */
    private Integer commentCount;

    /** 当前用户是否点赞；后台列表恒 false */
    private Boolean liked;

    /** 创建时间 */
    private LocalDateTime createTime;
}
