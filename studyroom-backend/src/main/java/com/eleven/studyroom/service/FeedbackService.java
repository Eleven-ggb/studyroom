package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.FeedbackCreateDTO;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.vo.FeedbackVO;

/**
 * C 端意见反馈（C29 提交 / C30 我的反馈）。
 */
public interface FeedbackService {

    /** 提交反馈，userId 取 token，handleStatus 固定 0 */
    FeedbackVO create(Long userId, FeedbackCreateDTO dto);

    /** 我的反馈（含处理回复 reply） */
    PageResult<FeedbackVO> myPage(Long userId, PageQuery query);
}
