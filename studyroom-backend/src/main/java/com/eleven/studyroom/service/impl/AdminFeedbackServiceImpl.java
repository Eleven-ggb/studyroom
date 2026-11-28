package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.FeedbackHandleDTO;
import com.eleven.studyroom.entity.Feedback;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.FeedbackMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminFeedbackService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.FeedbackVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * B 端反馈管理实现（B32 / B33）。
 */
@Slf4j
@Service
public class AdminFeedbackServiceImpl implements AdminFeedbackService {

    private static final String TARGET_TYPE = "feedback";
    private static final int NAME_PREVIEW_LENGTH = 30;

    @Autowired
    private FeedbackMapper feedbackMapper;
    @Autowired
    private AuditLogService auditLogService;

    @Override
    public PageResult<FeedbackVO> page(Integer handleStatus, Integer type, AdminPageQuery query) {
        LambdaQueryWrapper<Feedback> wrapper = new LambdaQueryWrapper<Feedback>()
                .eq(handleStatus != null, Feedback::getHandleStatus, handleStatus)
                .eq(type != null, Feedback::getType, type);
        if (query.isAsc()) {
            wrapper.orderByAsc(Feedback::getCreateTime).orderByAsc(Feedback::getId);
        } else {
            wrapper.orderByDesc(Feedback::getCreateTime).orderByDesc(Feedback::getId);
        }

        Page<Feedback> result = feedbackMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<FeedbackVO> rows = result.getRecords().stream()
                .map(AdminFeedbackServiceImpl::toVO).toList();

        log.debug("[B端反馈列表] handleStatus={} type={} total={}",
                handleStatus, type, result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FeedbackVO handle(LoginUser operator, Long id, FeedbackHandleDTO dto, String ip) {
        Feedback feedback = feedbackMapper.selectById(id);
        if (feedback == null) {
            throw BusinessException.fail("反馈不存在");
        }

        // 只改两个字段，用 Wrapper 精确指定列，避免把整条实体回写覆盖并发修改
        int rows = feedbackMapper.update(null, new LambdaUpdateWrapper<Feedback>()
                .set(Feedback::getHandleStatus, dto.getHandleStatus())
                .set(Feedback::getReply, dto.getReply().trim())
                .eq(Feedback::getId, id));
        if (rows == 0) {
            throw BusinessException.fail("反馈处理失败，请重试");
        }

        auditLogService.record(operator, AuditAction.HANDLE_FEEDBACK.getCode(),
                TARGET_TYPE, id, preview(feedback.getContent()), ip);
        log.info("[处理反馈] id={} operator={} handleStatus={}",
                id, operator.getId(), dto.getHandleStatus());

        // 回查返回权威结果（reply 已 trim）
        return toVO(feedbackMapper.selectById(id));
    }

    private static String preview(String text) {
        if (text == null) {
            return "";
        }
        String trimmed = text.strip();
        return trimmed.length() <= NAME_PREVIEW_LENGTH
                ? trimmed
                : trimmed.substring(0, NAME_PREVIEW_LENGTH) + "…";
    }

    private static FeedbackVO toVO(Feedback f) {
        FeedbackVO vo = new FeedbackVO();
        vo.setId(f.getId());
        vo.setUserId(f.getUserId());
        vo.setContent(f.getContent());
        vo.setType(f.getType());
        vo.setContact(f.getContact());
        vo.setHandleStatus(f.getHandleStatus());
        vo.setReply(f.getReply());
        vo.setCreateTime(f.getCreateTime());
        return vo;
    }
}
