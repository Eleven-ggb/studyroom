package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.common.QuerySupport;
import lombok.Getter;

import java.util.Set;

/**
 * B 端用户列表查询条件（契约 B03）。
 *
 * <p>只有 name 模糊与 accountStatus 精确两个筛选维度。{@code accountStatus}
 * 不做 0/1 之外的校验：传 2 查出来是空列表，属于「查无数据」而非「参数非法」，
 * 与 C16 的 reserveStatus 口径保持一致。</p>
 */
@Getter
public class AdminUserQuery {

    private static final Set<String> SORTABLE = Set.of("createTime");

    /** 昵称模糊 */
    private final String name;
    /** 1 正常 / 0 封禁，null 不限 */
    private final Integer accountStatus;
    private final long page;
    private final long pageSize;
    private final boolean asc;

    private AdminUserQuery(String name, Integer accountStatus, long page, long pageSize, boolean asc) {
        this.name = name;
        this.accountStatus = accountStatus;
        this.page = page;
        this.pageSize = pageSize;
        this.asc = asc;
    }

    public static AdminUserQuery from(String name, Integer accountStatus,
                                      String page, String pageSize, String sort, String order) {
        QuerySupport.validateSort(sort, SORTABLE);
        PageParams params = PageParams.of(page, pageSize);
        return new AdminUserQuery(QuerySupport.trimToNull(name), accountStatus,
                params.page(), params.pageSize(), QuerySupport.resolveAsc(order));
    }
}
