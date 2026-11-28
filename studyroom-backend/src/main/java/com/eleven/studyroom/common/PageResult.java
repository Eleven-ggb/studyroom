package com.eleven.studyroom.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * 分页数据体，作为 {@link Result#getData()} 的值返回。
 *
 * <p>契约见接口文档 2.2：</p>
 * <pre>{ "code": 1, "msg": "success", "data": { "total": 36, "rows": [ ... ] } }</pre>
 * <ul>
 *   <li>total：满足条件的总条数（不是总页数）</li>
 *   <li>rows：当前页记录</li>
 * </ul>
 *
 * <p>注意：契约要求请求页超过总页数时仍返回 code=1、total 为实际条数、rows 为空数组，
 * 因此 {@link #of(long, List)} 对 rows 的 null 做了空集合兜底（避免序列化成 null）。</p>
 *
 * @param <T> 行记录类型（一般传 VO，不直接透出 Entity）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 总条数 */
    private long total;
    /** 当前页数据 */
    private List<T> rows;

    /** 手工构造分页体 */
    public static <T> PageResult<T> of(long total, List<T> rows) {
        return new PageResult<>(total, rows == null ? Collections.emptyList() : rows);
    }

    /** 由 MyBatis-Plus 分页对象转换（配合 PaginationInnerInterceptor 使用） */
    public static <T> PageResult<T> of(IPage<T> page) {
        if (page == null) {
            return empty();
        }
        return of(page.getTotal(), page.getRecords());
    }

    /** 空结果（total=0、rows=[]） */
    public static <T> PageResult<T> empty() {
        return new PageResult<>(0L, Collections.emptyList());
    }
}
