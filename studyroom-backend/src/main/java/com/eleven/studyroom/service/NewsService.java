package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.ContentViewQuery;
import com.eleven.studyroom.vo.NewsPublicVO;

/**
 * C 端资讯浏览（C20 列表 / C21 详情）。
 */
public interface NewsService {

    /** 资讯列表，仅已发布 */
    PageResult<NewsPublicVO> page(ContentViewQuery query);

    /**
     * 资讯详情，仅已发布；当日首次访问使 viewCount +1。
     *
     * @param visitorId 访客标识（登录 uid / 匿名 IP+UA 摘要），用于当日去重
     * @throws com.eleven.studyroom.exception.BusinessException 4001 不存在 / 未发布
     */
    NewsPublicVO detail(Long id, String visitorId);
}
