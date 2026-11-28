package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.ContentViewQuery;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.entity.Announcement;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.AnnouncementMapper;
import com.eleven.studyroom.service.AnnouncementService;
import com.eleven.studyroom.vo.AnnouncementPublicVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * C 端公告浏览实现（C18 / C19）。
 */
@Slf4j
@Service
public class AnnouncementServiceImpl implements AnnouncementService {

    /** 已发布 */
    private static final int STATUS_PUBLISHED = 1;

    @Autowired
    private AnnouncementMapper announcementMapper;

    @Override
    public PageResult<AnnouncementPublicVO> page(ContentViewQuery query) {
        PageQuery paging = query.getPageQuery();
        LambdaQueryWrapper<Announcement> wrapper = new LambdaQueryWrapper<Announcement>()
                // 状态条件是硬过滤，不受任何参数影响：草稿永远不进 C 端列表
                .eq(Announcement::getPublishStatus, STATUS_PUBLISHED)
                .like(query.getTitle() != null, Announcement::getTitle, query.getTitle());

        // sort 已白名单（createTime / publishTime），这里只会走两个分支之一
        if ("publishTime".equals(paging.getSort())) {
            orderBy(wrapper, paging.isAsc(), true);
        } else {
            orderBy(wrapper, paging.isAsc(), false);
        }

        Page<Announcement> result = announcementMapper.selectPage(
                new Page<>(paging.getPage(), paging.getPageSize()), wrapper);
        List<AnnouncementPublicVO> rows = result.getRecords().stream()
                .map(AnnouncementServiceImpl::toVO).toList();

        log.debug("[C端公告列表] title={} sort={} total={}",
                query.getTitle(), paging.getSort(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    @Override
    public AnnouncementPublicVO detail(Long id) {
        Announcement announcement = announcementMapper.selectById(id);
        // 不存在与未发布用同一个 4001：C 端不应该能区分「没这条」和「有条草稿」
        if (announcement == null
                || !Integer.valueOf(STATUS_PUBLISHED).equals(announcement.getPublishStatus())) {
            log.debug("[C端公告详情] 不可见 id={} 存在={}", id, announcement != null);
            throw BusinessException.of(BizCode.CONTENT_NOT_FOUND);
        }
        return toVO(announcement);
    }

    /** 排序，统一追加 id 作次级键保证翻页稳定 */
    private static void orderBy(LambdaQueryWrapper<Announcement> wrapper, boolean asc,
                                boolean byPublishTime) {
        if (byPublishTime) {
            if (asc) {
                wrapper.orderByAsc(Announcement::getPublishTime).orderByAsc(Announcement::getId);
            } else {
                wrapper.orderByDesc(Announcement::getPublishTime).orderByDesc(Announcement::getId);
            }
            return;
        }
        if (asc) {
            wrapper.orderByAsc(Announcement::getCreateTime).orderByAsc(Announcement::getId);
        } else {
            wrapper.orderByDesc(Announcement::getCreateTime).orderByDesc(Announcement::getId);
        }
    }

    private static AnnouncementPublicVO toVO(Announcement a) {
        AnnouncementPublicVO vo = new AnnouncementPublicVO();
        vo.setId(a.getId());
        vo.setTitle(a.getTitle());
        vo.setContent(a.getContent());
        vo.setPublishTime(a.getPublishTime());
        vo.setCreateTime(a.getCreateTime());
        return vo;
    }
}
