package com.eleven.studyroom.service.support;

import java.util.List;

/**
 * B 端「按作者筛选」的解析结果。
 *
 * <p><b>为什么不用 {@code null} 表示「不筛选」：</b>{@code null} 与「空列表」在
 * {@code LambdaQueryWrapper.in(...)} 里是两种完全相反的结果 —— 不传条件返回全部，
 * 传空集合则会拼出 {@code IN ()} 直接 SQL 语法错误。用一个显式的三态对象，
 * 让调用方无法把这层区别写错：</p>
 * <ul>
 *   <li>{@link #NONE}：没填作者条件，不加 {@code IN}</li>
 *   <li>applied 且 ids 非空：正常加 {@code IN}</li>
 *   <li>applied 且 ids 为空：条件生效但没人匹配，见 {@link #matchesNothing()}</li>
 * </ul>
 *
 * @param applied 是否对作者列加了筛选条件
 * @param ids     命中的用户 ID（可能为空，表示一个都没匹配上）
 */
public record AuthorFilter(boolean applied, List<Long> ids) {

    /** 未填写作者条件 */
    public static final AuthorFilter NONE = new AuthorFilter(false, List.of());

    public AuthorFilter {
        ids = ids == null ? List.of() : List.copyOf(ids);
    }

    /**
     * 条件生效但无任何用户匹配。
     *
     * <p>这时必须直接返回空页，而不是让 {@code IN} 空集合进 SQL：
     * 前者是「查无此人」的正确答案，后者是 500。</p>
     */
    public boolean matchesNothing() {
        return applied && ids.isEmpty();
    }
}
