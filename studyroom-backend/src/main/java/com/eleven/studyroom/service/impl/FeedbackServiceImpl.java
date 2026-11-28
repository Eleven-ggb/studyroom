package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.FeedbackCreateDTO;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.entity.Feedback;
import com.eleven.studyroom.mapper.FeedbackMapper;
import com.eleven.studyroom.service.FeedbackService;
import com.eleven.studyroom.vo.FeedbackVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * C 端意见反馈实现（C29 / C30）。
 */
@Slf4j
@Service
public class FeedbackServiceImpl implements FeedbackService {

    /** 未处理 */
    private static final int STATUS_PENDING = 0;

    @Autowired
    private FeedbackMapper feedbackMapper;

    @Override
    public FeedbackVO create(Long userId, FeedbackCreateDTO dto) {
        Feedback feedback = new Feedback();
        feedback.setUserId(userId);
        feedback.setContent(dto.getContent().trim());
        feedback.setType(dto.getType());
        // 联系方式允许清空：前端默认带出手机号，用户可删。空串必须落 NULL，
        // 否则「有联系方式」与「没联系方式」在库里会变成两种表达
        feedback.setContact(blankToNull(dto.getContact()));
        feedback.setHandleStatus(STATUS_PENDING);
        feedback.setCreateTime(LocalDateTime.now());
        feedbackMapper.insert(feedback);

        log.info("[C端反馈] id={} userId={} type={}", feedback.getId(), userId, feedback.getType());
        return toVO(feedback);
    }

    @Override
    public PageResult<FeedbackVO> myPage(Long userId, PageQuery query) {
        LambdaQueryWrapper<Feedback> wrapper = new LambdaQueryWrapper<Feedback>()
                .eq(Feedback::getUserId, userId);
        if (query.isAsc()) {
            wrapper.orderByAsc(Feedback::getCreateTime).orderByAsc(Feedback::getId);
        } else {
            wrapper.orderByDesc(Feedback::getCreateTime).orderByDesc(Feedback::getId);
        }

        Page<Feedback> result = feedbackMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<FeedbackVO> rows = result.getRecords().stream()
                .map(FeedbackServiceImpl::toVO).toList();
        log.debug("[C端我的反馈] userId={} total={}", userId, result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private static FeedbackVO toVO(Feedback f) {
        FeedbackVO vo = new FeedbackVO();
        vo.setId(f.getId());
        vo.setUserId(f.getUserId());
        vo.setContent(f.getContent());
        vo.setType(f.getType());
        vo.setContact(f.getContact());
        vo.setHandleStatus(f.getHandleStatus());
        // 未处理时 reply 为 NULL，照样下发 null（VO 上是 @JsonInclude(ALWAYS)），前端判空即可
        vo.setReply(f.getReply());
        vo.setCreateTime(f.getCreateTime());
        return vo;
    }
}
