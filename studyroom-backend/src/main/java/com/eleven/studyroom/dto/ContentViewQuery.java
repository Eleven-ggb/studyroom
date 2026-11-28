package com.eleven.studyroom.dto;

import lombok.Getter;

import java.util.Set;

/**
 * C 端公告 / 资讯列表查询参数（C18 / C20）。
 *
 * <p>两个列表的筛选维度完全一样（只有标题模糊），但**排序白名单不同**：
 * 资讯支持按 {@code viewCount} 排（首页热门），公告没有阅读量字段。
 * 用两个工厂方法把白名单钉在各自入口，避免「公告也接受 sort=viewCount 然后报 SQL 错」。</p>
 */
@Getter
public class ContentViewQuery {

    /** 公告：只有创建时间和发布时间可排 */
    private static final Set<String> ANNOUNCEMENT_SORTABLE = Set.of("createTime", "publishTime");
    /** 资讯：多一个阅读量 */
    private static final Set<String> NEWS_SORTABLE = Set.of("publishTime", "viewCount", "createTime");

    private final String title;
    private final PageQuery pageQuery;

    private ContentViewQuery(String title, PageQuery pageQuery) {
        this.title = title;
        this.pageQuery = pageQuery;
    }

    /** C18 公告列表：默认 createTime desc（契约 4.4） */
    public static ContentViewQuery forAnnouncement(String title, String page, String pageSize,
                                                   String sort, String order) {
        return new ContentViewQuery(trim(title),
                PageQuery.from(page, pageSize, sort, order,
                        ANNOUNCEMENT_SORTABLE, PageQuery.SORT_CREATE_TIME, false));
    }

    /** C20 资讯列表：默认 publishTime desc，首页热门显式传 sort=viewCount */
    public static ContentViewQuery forNews(String title, String page, String pageSize,
                                           String sort, String order) {
        return new ContentViewQuery(trim(title),
                PageQuery.from(page, pageSize, sort, order,
                        NEWS_SORTABLE, "publishTime", false));
    }

    private static String trim(String title) {
        return (title == null || title.isBlank()) ? null : title.trim();
    }
}
