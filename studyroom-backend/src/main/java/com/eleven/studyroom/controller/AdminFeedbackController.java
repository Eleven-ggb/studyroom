package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.FeedbackHandleDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminFeedbackService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.FeedbackVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/**
 * B 端反馈管理接口（契约 B32 / B33）。
 */
@RestController
@RequestMapping("/api/admin/feedbacks")
public class AdminFeedbackController {

    private static final Set<String> SORTABLE = Set.of(AdminPageQuery.SORT_CREATE_TIME);

    @Autowired
    private AdminFeedbackService adminFeedbackService;

    /**
     * GET /api/admin/feedbacks —— 反馈分页列表（B32）。
     *
     * @param handleStatus 0 未处理 / 1 已处理，可空
     * @param type         1 系统问题 / 2 环境建议，可空
     */
    @GetMapping
    public Result<PageResult<FeedbackVO>> page(
            @RequestParam(required = false) Integer handleStatus,
            @RequestParam(required = false) Integer type,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminPageQuery query = AdminPageQuery.createTimeOnly(page, pageSize, sort, order);
        return Result.success(adminFeedbackService.page(handleStatus, type, query));
    }

    /**
     * PUT /api/admin/feedbacks/{id} —— 处理反馈（B33）。
     *
     * <p>body 形如 {@code {"handleStatus":1,"reply":"已修复，感谢反馈"}}；
     * 成功写审计 {@code handleFeedback}。</p>
     */
    @PutMapping("/{id}")
    public Result<FeedbackVO> handle(@PathVariable("id") Long id,
                                     @Valid @RequestBody FeedbackHandleDTO dto,
                                     HttpServletRequest httpRequest) {
        return Result.success(adminFeedbackService.handle(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }
}
