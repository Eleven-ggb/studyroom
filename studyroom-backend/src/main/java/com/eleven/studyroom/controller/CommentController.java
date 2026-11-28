package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.CommentService;
import com.eleven.studyroom.vo.CommentVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 我的评论（契约 C28）。
 *
 * <p><b>单独一个 Controller 而不是挂在 /api/posts 下：</b>路径是 {@code /api/comments/my}，
 * 与帖子资源无关，放这里路由更直白。</p>
 */
@RestController
@RequestMapping("/api/comments")
public class CommentController {

    @Autowired
    private CommentService commentService;

    /**
     * GET /api/comments/my —— 当前用户发过的评论。
     *
     * <p>authorId 强制取 token：即使请求里带 {@code authorId=1} 也不会被读取，
     * 因为方法签名里根本没有这个参数（契约 C28「忽略请求参数」）。</p>
     */
    @GetMapping("/my")
    public Result<PageResult<CommentVO>> my(
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize) {

        return Result.success(commentService.myPage(UserContext.getUserId(),
                PageQuery.createTimeDesc(page, pageSize, sort, order)));
    }
}
