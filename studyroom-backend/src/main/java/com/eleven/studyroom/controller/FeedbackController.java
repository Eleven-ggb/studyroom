package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.FeedbackCreateDTO;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.FeedbackService;
import com.eleven.studyroom.vo.FeedbackVO;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 意见反馈接口（契约 C29 提交 / C30 我的反馈）。
 */
@RestController
@RequestMapping("/api/feedbacks")
public class FeedbackController {

    @Autowired
    private FeedbackService feedbackService;

    /**
     * POST /api/feedbacks —— 提交反馈。
     *
     * <p>type 只接受 1（系统问题）/ 2（环境建议），其他值在 DTO 校验阶段被拦成 400。</p>
     */
    @PostMapping
    public Result<FeedbackVO> create(@Valid @RequestBody FeedbackCreateDTO dto) {
        return Result.success(feedbackService.create(UserContext.getUserId(), dto));
    }

    /**
     * GET /api/feedbacks/my —— 我的反馈，含处理回复 reply。
     */
    @GetMapping("/my")
    public Result<PageResult<FeedbackVO>> my(
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize) {

        return Result.success(feedbackService.myPage(UserContext.getUserId(),
                PageQuery.createTimeDesc(page, pageSize, sort, order)));
    }
}
