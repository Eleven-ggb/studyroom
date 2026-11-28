package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.QuerySupport;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.NewsSaveDTO;
import com.eleven.studyroom.entity.News;
import com.eleven.studyroom.entity.ViewRecord;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.NewsMapper;
import com.eleven.studyroom.mapper.ViewRecordMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminNewsService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.NewsVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * B 端资讯管理实现（B43 ~ B47）。
 */
@Slf4j
@Service
public class AdminNewsServiceImpl implements AdminNewsService {

    private static final String TARGET_TYPE = "news";
    /** view_record.target_type 中资讯的取值 */
    private static final String VIEW_TARGET_NEWS = "news";
    /** 草稿 */
    private static final int STATUS_DRAFT = 0;
    /** 已发布 */
    private static final int STATUS_PUBLISHED = 1;

    @Autowired
    private NewsMapper newsMapper;
    @Autowired
    private ViewRecordMapper viewRecordMapper;
    @Autowired
    private AuditLogService auditLogService;

    @Override
    public PageResult<NewsVO> page(String title, Integer publishStatus, AdminPageQuery query) {
        LambdaQueryWrapper<News> wrapper = new LambdaQueryWrapper<News>()
                .like(QuerySupport.trimToNull(title) != null, News::getTitle,
                        QuerySupport.trimToNull(title))
                .eq(publishStatus != null, News::getPublishStatus, publishStatus);

        boolean byPublishTime = AdminPageQuery.SORT_PUBLISH_TIME.equals(query.getSort());
        if (byPublishTime) {
            // 草稿 publish_time 为 NULL，DESC 时排在最后（MySQL 对 DESC 的 NULL 排序规则）
            if (query.isAsc()) {
                wrapper.orderByAsc(News::getPublishTime).orderByAsc(News::getId);
            } else {
                wrapper.orderByDesc(News::getPublishTime).orderByDesc(News::getId);
            }
        } else {
            if (query.isAsc()) {
                wrapper.orderByAsc(News::getCreateTime).orderByAsc(News::getId);
            } else {
                wrapper.orderByDesc(News::getCreateTime).orderByDesc(News::getId);
            }
        }

        Page<News> result = newsMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<NewsVO> rows = result.getRecords().stream()
                .map(AdminNewsServiceImpl::toVO).toList();
        log.debug("[B端资讯列表] title={} publishStatus={} total={}",
                title, publishStatus, result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NewsVO create(LoginUser operator, NewsSaveDTO dto, String ip) {
        News news = new News();
        news.setTitle(dto.getTitle().trim());
        news.setContent(dto.getContent());
        news.setCoverImage(blankToNull(dto.getCoverImage()));
        // 契约 B44：新建即草稿，阅读量从 0 开始
        news.setPublishStatus(STATUS_DRAFT);
        news.setViewCount(0);
        news.setCreateTime(LocalDateTime.now());
        newsMapper.insert(news);

        auditLogService.record(operator, AuditAction.CREATE_NEWS.getCode(),
                TARGET_TYPE, news.getId(), news.getTitle(), ip);
        log.info("[新建资讯] id={} title={}", news.getId(), news.getTitle());
        return toVO(news);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NewsVO update(LoginUser operator, Long id, NewsSaveDTO dto, String ip) {
        News news = newsMapper.selectById(id);
        if (news == null) {
            throw BusinessException.fail("资讯不存在");
        }

        newsMapper.update(null, new LambdaUpdateWrapper<News>()
                .set(News::getTitle, dto.getTitle().trim())
                .set(News::getContent, dto.getContent())
                .set(News::getCoverImage, blankToNull(dto.getCoverImage()))
                .eq(News::getId, id));

        auditLogService.record(operator, AuditAction.UPDATE_NEWS.getCode(),
                TARGET_TYPE, id, dto.getTitle().trim(), ip);
        log.info("[修改资讯] id={}", id);
        return toVO(newsMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public NewsVO publish(LoginUser operator, Long id, String ip) {
        News news = newsMapper.selectById(id);
        if (news == null) {
            throw BusinessException.fail("资讯不存在");
        }

        // 幂等：重复发布不刷新 publishTime，避免把旧资讯顶到列表第一位
        if (Integer.valueOf(STATUS_PUBLISHED).equals(news.getPublishStatus())) {
            log.info("[发布资讯] 已是发布态，跳过 id={}", id);
            return toVO(news);
        }

        LocalDateTime now = LocalDateTime.now();
        newsMapper.update(null, new LambdaUpdateWrapper<News>()
                .set(News::getPublishStatus, STATUS_PUBLISHED)
                .set(News::getPublishTime, now)
                .eq(News::getId, id));

        auditLogService.record(operator, AuditAction.PUBLISH_CONTENT.getCode(),
                TARGET_TYPE, id, news.getTitle(), ip);
        log.info("[发布资讯] id={} publishTime={}", id, now);
        return toVO(newsMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(LoginUser operator, Long id, String ip) {
        News news = newsMapper.selectById(id);
        if (news == null) {
            throw BusinessException.fail("资讯不存在");
        }

        // 先清浏览记录（多态表必须带 target_type，否则会误删同 id 的帖子记录），再删主表
        int views = viewRecordMapper.delete(new LambdaQueryWrapper<ViewRecord>()
                .eq(ViewRecord::getTargetType, VIEW_TARGET_NEWS)
                .eq(ViewRecord::getTargetId, id));
        newsMapper.deleteById(id);

        auditLogService.record(operator, AuditAction.DELETE_CONTENT.getCode(),
                TARGET_TYPE, id, news.getTitle(), ip);
        log.info("[删除资讯] id={} 级联删除 view_record={}", id, views);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static NewsVO toVO(News n) {
        NewsVO vo = new NewsVO();
        vo.setId(n.getId());
        vo.setTitle(n.getTitle());
        vo.setContent(n.getContent());
        vo.setCoverImage(n.getCoverImage());
        vo.setPublishStatus(n.getPublishStatus());
        vo.setPublishTime(n.getPublishTime());
        vo.setViewCount(n.getViewCount());
        vo.setCreateTime(n.getCreateTime());
        return vo;
    }
}
