package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.common.QuerySupport;
import com.eleven.studyroom.exception.BusinessException;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Set;

/**
 * C 端帖子列表查询参数（C22）。
 *
 * <p><b>sort 只允许 hot / createTime：</b>契约明确「默认 hot，可切 createTime」，
 * 其余字段一律 400 + code=0。这里比后台 B28 更严格（后台还允许 likeCount/viewCount），
 * 因为 C 端前端只发了这两个值 —— 放开更多字段等于默许前端依赖未承诺的行为。</p>
 *
 * <p><b>hot 是派生排序，不是数据库列：</b>{@code like_count + comment_count}，
 * 由 {@link #orderBy()} 生成常量片段交给 XML 的 {@code ORDER BY ${orderBy}}。
 * 该片段只可能是下面 4 个固定字符串之一，用户输入进不来。</p>
 */
@Getter
public class PostListQuery {

    /** 热榜（点赞 + 评论） */
    public static final String SORT_HOT = "hot";

    private static final Set<String> SORTABLE = Set.of(SORT_HOT, PageQuery.SORT_CREATE_TIME);

    private final String title;
    private final Long categoryId;
    private final Long authorId;
    private final String sort;
    private final long page;
    private final long pageSize;
    private final boolean asc;

    private PostListQuery(String title, Long categoryId, Long authorId, String sort,
                          long page, long pageSize, boolean asc) {
        this.title = title;
        this.categoryId = categoryId;
        this.authorId = authorId;
        this.sort = sort;
        this.page = page;
        this.pageSize = pageSize;
        this.asc = asc;
    }

    public static PostListQuery from(String title, Long categoryId, Long authorId,
                                     String page, String pageSize, String sort, String order) {
        QuerySupport.validateSort(sort, SORTABLE);
        PageParams params = PageParams.of(page, pageSize);
        String effectiveSort = (sort == null || sort.isBlank()) ? SORT_HOT : sort.trim();
        return new PostListQuery(QuerySupport.trimToNull(title), categoryId, authorId,
                effectiveSort, params.page(), params.pageSize(),
                QuerySupport.resolveAsc(order));
    }

    /**
     * 生成 ORDER BY 片段。
     *
     * <p>每个分支都追加 {@code id} 作次级键：hot 值相同（比如全是 0 赞 0 评论）时，
     * 没有次级键会导致翻页出现重复行/漏行 —— MySQL 对等值行的返回顺序不保证稳定。</p>
     *
     * <p>开头的白名单判断在正常路径走不到（{@link #from} 已经拦过），
     * 但这个返回值会原样拼进 SQL，多一道判断的代价几乎为零。</p>
     */
    public String orderBy() {
        if (!SORTABLE.contains(sort)) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "不支持的排序字段：" + sort, HttpStatus.BAD_REQUEST);
        }
        String direction = asc ? "ASC" : "DESC";
        if (SORT_HOT.equals(sort)) {
            return "(like_count + comment_count) " + direction + ", id " + direction;
        }
        return "create_time " + direction + ", id " + direction;
    }
}
