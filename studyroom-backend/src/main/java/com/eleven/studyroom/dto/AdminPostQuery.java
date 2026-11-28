package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.common.QuerySupport;
import lombok.Getter;

import java.util.Set;

/**
 * B 端帖子列表查询条件（契约 B28）。
 *
 * <p>排序允许 {@code likeCount / viewCount / commentCount}（契约明示「亦可 sort=likeCount 等真实字段」），
 * 对应表上的 {@code idx_hot(like_count, comment_count)} 等索引；这些值也正好是运营想看的
 * 「热门内容」维度。仍走白名单 —— 允许更多字段不等于允许任意字符串。</p>
 */
@Getter
public class AdminPostQuery {

    private static final Set<String> SORTABLE =
            Set.of("createTime", "likeCount", "viewCount", "commentCount");

    private final String title;
    private final Long categoryId;
    private final Long authorId;
    private final long page;
    private final long pageSize;
    /** 已校验的排序字段（必有值） */
    private final String sort;
    private final boolean asc;

    private AdminPostQuery(String title, Long categoryId, Long authorId,
                           long page, long pageSize, String sort, boolean asc) {
        this.title = title;
        this.categoryId = categoryId;
        this.authorId = authorId;
        this.page = page;
        this.pageSize = pageSize;
        this.sort = sort;
        this.asc = asc;
    }

    public static AdminPostQuery from(String title, Long categoryId, Long authorId,
                                      String page, String pageSize, String sort, String order) {
        QuerySupport.validateSort(sort, SORTABLE);
        PageParams params = PageParams.of(page, pageSize);
        String effectiveSort = (sort == null || sort.isBlank()) ? "createTime" : sort.trim();
        return new AdminPostQuery(QuerySupport.trimToNull(title), categoryId, authorId,
                params.page(), params.pageSize(), effectiveSort, QuerySupport.resolveAsc(order));
    }
}
