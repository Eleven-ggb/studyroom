package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.common.QuerySupport;
import lombok.Getter;

import java.util.Set;

/**
 * C 端通用分页查询参数。
 *
 * <p><b>为什么不复用 {@code AdminPageQuery}：</b>那个类叫 Admin，语义是「后台列表」，
 * 直接拿到 C 端接口上用会让后面维护的人误以为 C 端也在用后台口径。两者实现逻辑一样，
 * 但排序白名单和默认值完全不同 —— C 端帖子默认 {@code hot}，后台默认 {@code createTime}，
 * 混用迟早出现「同一个 sort 参数在两端表现不一致」。</p>
 *
 * <p><b>排序字段一律白名单：</b>{@code sort} 最终会进入 SQL 的 ORDER BY
 * （C 端帖子列表走 XML 的 {@code ${orderBy}}），只接受调用方声明的枚举字段，
 * 其余一律 400 + code=0（契约 C22 明确要求「非约定排序字段返回 HTTP 400」）。</p>
 */
@Getter
public class PageQuery {

    /** 默认/最常用的排序字段 */
    public static final String SORT_CREATE_TIME = "createTime";

    private final String sort;
    private final long page;
    private final long pageSize;
    private final boolean asc;

    private PageQuery(String sort, long page, long pageSize, boolean asc) {
        this.sort = sort;
        this.page = page;
        this.pageSize = pageSize;
        this.asc = asc;
    }

    /**
     * 构造分页参数。
     *
     * @param sort        排序字段，null/空用 {@code defaultSort}
     * @param order       排序方向，null/空用 {@code defaultAsc}
     * @param allowedSort 允许的排序字段
     * @param defaultSort 默认排序字段
     * @param defaultAsc  默认排序方向
     */
    public static PageQuery from(String page, String pageSize, String sort, String order,
                                 Set<String> allowedSort, String defaultSort, boolean defaultAsc) {
        QuerySupport.validateSort(sort, allowedSort);
        PageParams params = PageParams.of(page, pageSize);
        String effectiveSort = (sort == null || sort.isBlank()) ? defaultSort : sort.trim();
        return new PageQuery(effectiveSort, params.page(), params.pageSize(),
                QuerySupport.resolveAsc(order, defaultAsc));
    }

    /** 只允许按 createTime 排序（评论列表、我的评论、我的反馈） */
    public static PageQuery createTimeDesc(String page, String pageSize, String sort, String order) {
        return from(page, pageSize, sort, order, Set.of(SORT_CREATE_TIME), SORT_CREATE_TIME, false);
    }
}
