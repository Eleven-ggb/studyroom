package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.ContentViewQuery;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.entity.News;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.NewsMapper;
import com.eleven.studyroom.service.NewsService;
import com.eleven.studyroom.service.support.ViewCounter;
import com.eleven.studyroom.vo.NewsPublicVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * C 端资讯浏览实现（C20 / C21）。
 */
@Slf4j
@Service
public class NewsServiceImpl implements NewsService {

    /** 已发布 */
    private static final int STATUS_PUBLISHED = 1;

    @Autowired
    private NewsMapper newsMapper;
    @Autowired
    private ViewCounter viewCounter;

    @Override
    public PageResult<NewsPublicVO> page(ContentViewQuery query) {
        PageQuery paging = query.getPageQuery();
        LambdaQueryWrapper<News> wrapper = new LambdaQueryWrapper<News>()
                .eq(News::getPublishStatus, STATUS_PUBLISHED)
                .like(query.getTitle() != null, News::getTitle, query.getTitle());

        // sort 白名单：publishTime（默认）/ viewCount（首页热门）/ createTime
        switch (paging.getSort()) {
            case "viewCount" -> {
                if (paging.isAsc()) {
                    wrapper.orderByAsc(News::getViewCount).orderByAsc(News::getId);
                } else {
                    wrapper.orderByDesc(News::getViewCount).orderByDesc(News::getId);
                }
            }
            case "createTime" -> {
                if (paging.isAsc()) {
                    wrapper.orderByAsc(News::getCreateTime).orderByAsc(News::getId);
                } else {
                    wrapper.orderByDesc(News::getCreateTime).orderByDesc(News::getId);
                }
            }
            default -> {
                if (paging.isAsc()) {
                    wrapper.orderByAsc(News::getPublishTime).orderByAsc(News::getId);
                } else {
                    wrapper.orderByDesc(News::getPublishTime).orderByDesc(News::getId);
                }
            }
        }

        Page<News> result = newsMapper.selectPage(
                new Page<>(paging.getPage(), paging.getPageSize()), wrapper);
        List<NewsPublicVO> rows = result.getRecords().stream()
                .map(NewsServiceImpl::toVO).toList();

        log.debug("[C端资讯列表] title={} sort={} total={}",
                query.getTitle(), paging.getSort(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    /**
     * 资讯详情 + 阅读量累加。
     *
     * <p><b>为什么整个方法加事务：</b>「写浏览记录」和「阅读量 +1」必须同生共死。
     * 若分开提交，insert 成功而 update 失败（比如连接断开），这条访问就永久丢失了
     * —— 因为唯一索引已经占位，当天再也不会重试。</p>
     *
     * <p><b>为什么 +1 之后要重新查一次：</b>响应里的 viewCount 应该是「本次访问之后」的值，
     * 否则用户刷新一次看到数字没变，会以为防刷把自己也防掉了。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public NewsPublicVO detail(Long id, String visitorId) {
        News news = newsMapper.selectById(id);
        if (news == null || !Integer.valueOf(STATUS_PUBLISHED).equals(news.getPublishStatus())) {
            log.debug("[C端资讯详情] 不可见 id={} 存在={}", id, news != null);
            throw BusinessException.of(BizCode.CONTENT_NOT_FOUND);
        }

        if (viewCounter.recordOnce(visitorId, ViewCounter.TARGET_NEWS, id)) {
            newsMapper.incrementViewCount(id);
            log.debug("[C端资讯详情] 当日首次访问，阅读量 +1 id={} visitor={}", id, visitorId);
            news = newsMapper.selectById(id);
        }
        return toVO(news);
    }

    private static NewsPublicVO toVO(News n) {
        NewsPublicVO vo = new NewsPublicVO();
        vo.setId(n.getId());
        vo.setTitle(n.getTitle());
        vo.setContent(n.getContent());
        vo.setCoverImage(n.getCoverImage());
        vo.setPublishTime(n.getPublishTime());
        vo.setViewCount(n.getViewCount());
        vo.setCreateTime(n.getCreateTime());
        return vo;
    }
}
