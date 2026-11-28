package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.QuerySupport;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AnnouncementSaveDTO;
import com.eleven.studyroom.entity.Announcement;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.AnnouncementMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminAnnouncementService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.AnnouncementVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * B 端公告管理实现（B38 ~ B42）。
 */
@Slf4j
@Service
public class AdminAnnouncementServiceImpl implements AdminAnnouncementService {

    private static final String TARGET_TYPE = "announcement";
    /** 草稿 */
    private static final int STATUS_DRAFT = 0;
    /** 已发布 */
    private static final int STATUS_PUBLISHED = 1;

    @Autowired
    private AnnouncementMapper announcementMapper;
    @Autowired
    private AuditLogService auditLogService;

    @Override
    public PageResult<AnnouncementVO> page(String title, Integer publishStatus, AdminPageQuery query) {
        LambdaQueryWrapper<Announcement> wrapper = new LambdaQueryWrapper<Announcement>()
                .like(QuerySupport.trimToNull(title) != null, Announcement::getTitle,
                        QuerySupport.trimToNull(title))
                .eq(publishStatus != null, Announcement::getPublishStatus, publishStatus);

        boolean byPublishTime = AdminPageQuery.SORT_PUBLISH_TIME.equals(query.getSort());
        if (byPublishTime) {
            // 草稿的 publish_time 是 NULL：DESC 时 MySQL 把 NULL 排最后，正好让草稿沉底
            if (query.isAsc()) {
                wrapper.orderByAsc(Announcement::getPublishTime).orderByAsc(Announcement::getId);
            } else {
                wrapper.orderByDesc(Announcement::getPublishTime).orderByDesc(Announcement::getId);
            }
        } else {
            if (query.isAsc()) {
                wrapper.orderByAsc(Announcement::getCreateTime).orderByAsc(Announcement::getId);
            } else {
                wrapper.orderByDesc(Announcement::getCreateTime).orderByDesc(Announcement::getId);
            }
        }

        Page<Announcement> result = announcementMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<AnnouncementVO> rows = result.getRecords().stream()
                .map(AdminAnnouncementServiceImpl::toVO).toList();
        log.debug("[B端公告列表] title={} publishStatus={} total={}",
                title, publishStatus, result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO create(LoginUser operator, AnnouncementSaveDTO dto, String ip) {
        Announcement announcement = new Announcement();
        announcement.setTitle(dto.getTitle().trim());
        announcement.setContent(dto.getContent());
        // 契约 B39：新建即草稿，publishTime 留空
        announcement.setPublishStatus(STATUS_DRAFT);
        announcement.setCreateTime(LocalDateTime.now());
        announcementMapper.insert(announcement);

        auditLogService.record(operator, AuditAction.CREATE_ANNOUNCEMENT.getCode(),
                TARGET_TYPE, announcement.getId(), announcement.getTitle(), ip);
        log.info("[新建公告] id={} title={}", announcement.getId(), announcement.getTitle());
        return toVO(announcement);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO update(LoginUser operator, Long id, AnnouncementSaveDTO dto, String ip) {
        Announcement announcement = announcementMapper.selectById(id);
        if (announcement == null) {
            throw BusinessException.fail("公告不存在");
        }

        announcementMapper.update(null, new LambdaUpdateWrapper<Announcement>()
                .set(Announcement::getTitle, dto.getTitle().trim())
                .set(Announcement::getContent, dto.getContent())
                .eq(Announcement::getId, id));

        auditLogService.record(operator, AuditAction.UPDATE_ANNOUNCEMENT.getCode(),
                TARGET_TYPE, id, dto.getTitle().trim(), ip);
        log.info("[修改公告] id={}", id);
        return toVO(announcementMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public AnnouncementVO publish(LoginUser operator, Long id, String ip) {
        Announcement announcement = announcementMapper.selectById(id);
        if (announcement == null) {
            throw BusinessException.fail("公告不存在");
        }

        // 幂等：已发布过的不刷新 publishTime，避免重复点击把公告顶到列表第一位
        if (Integer.valueOf(STATUS_PUBLISHED).equals(announcement.getPublishStatus())) {
            log.info("[发布公告] 已是发布态，跳过 id={}", id);
            return toVO(announcement);
        }

        LocalDateTime now = LocalDateTime.now();
        announcementMapper.update(null, new LambdaUpdateWrapper<Announcement>()
                .set(Announcement::getPublishStatus, STATUS_PUBLISHED)
                .set(Announcement::getPublishTime, now)
                .eq(Announcement::getId, id));

        auditLogService.record(operator, AuditAction.PUBLISH_CONTENT.getCode(),
                TARGET_TYPE, id, announcement.getTitle(), ip);
        log.info("[发布公告] id={} publishTime={}", id, now);
        return toVO(announcementMapper.selectById(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(LoginUser operator, Long id, String ip) {
        Announcement announcement = announcementMapper.selectById(id);
        if (announcement == null) {
            throw BusinessException.fail("公告不存在");
        }

        announcementMapper.deleteById(id);
        auditLogService.record(operator, AuditAction.DELETE_CONTENT.getCode(),
                TARGET_TYPE, id, announcement.getTitle(), ip);
        log.info("[删除公告] id={}", id);
    }

    private static AnnouncementVO toVO(Announcement a) {
        AnnouncementVO vo = new AnnouncementVO();
        vo.setId(a.getId());
        vo.setTitle(a.getTitle());
        vo.setContent(a.getContent());
        vo.setPublishStatus(a.getPublishStatus());
        vo.setPublishTime(a.getPublishTime());
        vo.setCreateTime(a.getCreateTime());
        return vo;
    }
}
