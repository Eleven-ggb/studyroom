package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.FeedbackHandleDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.FeedbackVO;

/**
 * B 端反馈管理（契约 B32 列表 / B33 处理）。
 *
 * <p>反馈只由用户提交（C29），后台只读 + 处理，<b>没有删除接口</b>：
 * 反馈是用户诉求的凭证，删掉就再也无法追溯「用户提过什么、我们怎么回的」。</p>
 */
public interface AdminFeedbackService {

    /**
     * 反馈分页列表（B32）。
     *
     * @param handleStatus 0 未处理 / 1 已处理，可空
     * @param type         1 系统问题 / 2 环境建议，可空
     */
    PageResult<FeedbackVO> page(Integer handleStatus, Integer type, AdminPageQuery query);

    /**
     * 处理反馈（B33）：写回复并置 handleStatus=1，写审计 {@code handleFeedback}。
     *
     * @throws com.eleven.studyroom.exception.BusinessException code=0 反馈不存在
     */
    FeedbackVO handle(LoginUser operator, Long id, FeedbackHandleDTO dto, String ip);
}
