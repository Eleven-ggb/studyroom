package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.common.QuerySupport;
import lombok.Getter;

import java.util.Set;

/**
 * 通用后台分页查询参数（B05 / B08 / B30 / B32 / B34 / B38 / B43 共用）。
 *
 * <p>这些接口的筛选维度各不相同，但分页部分完全一样：page/pageSize 归一化 +
 * 排序字段白名单 + 方向解析。与其写 7 个只有字段名不同的 DTO，不如抽一个通用的，
 * 各接口通过 {@code allowedSort} 声明自己支持哪些排序字段。</p>
 *
 * <p>{@link #sort} 在构造时就已落成<b>确定值</b>（未传则用 defaultSort），
 * 这样 Service 里可以直接 switch，不必到处判空。</p>
 */
@Getter
public class AdminPageQuery {

    /** 默认排序字段：创建时间 */
    public static final String SORT_CREATE_TIME = "createTime";
    /** 轮播图排序字段 */
    public static final String SORT_SORT = "sort";
    /** 发布时间排序字段 */
    public static final String SORT_PUBLISH_TIME = "publishTime";

    /** 生效的排序字段（必有值） */
    private final String sort;
    /** 页码 ≥1 */
    private final long page;
    /** 每页条数 1~100 */
    private final long pageSize;
    /** 是否升序 */
    private final boolean asc;

    private AdminPageQuery(String sort, long page, long pageSize, boolean asc) {
        this.sort = sort;
        this.page = page;
        this.pageSize = pageSize;
        this.asc = asc;
    }

    /**
     * 构造分页参数。
     *
     * @param page        原始 page，非整数/越界静默归一化（契约 2.6）
     * @param pageSize    原始 pageSize，默认 10、上限 100
     * @param sort        原始 sort，null/空用 defaultSort
     * @param order       原始 order，null/空用 defaultAsc
     * @param allowedSort 该接口允许的排序字段
     * @param defaultSort 默认排序字段（必须属于 allowedSort）
     * @param defaultAsc  默认方向
     */
    public static AdminPageQuery from(String page, String pageSize, String sort, String order,
                                      Set<String> allowedSort, String defaultSort, boolean defaultAsc) {
        QuerySupport.validateSort(sort, allowedSort);
        PageParams params = PageParams.of(page, pageSize);
        String effectiveSort = (sort == null || sort.isBlank()) ? defaultSort : sort.trim();
        return new AdminPageQuery(effectiveSort, params.page(), params.pageSize(),
                QuerySupport.resolveAsc(order, defaultAsc));
    }

    /** 仅 createTime 一种排序字段的快捷构造（B05 / B08 / B30 / B32） */
    public static AdminPageQuery createTimeOnly(String page, String pageSize, String sort, String order) {
        return from(page, pageSize, sort, order, Set.of(SORT_CREATE_TIME), SORT_CREATE_TIME, false);
    }
}
