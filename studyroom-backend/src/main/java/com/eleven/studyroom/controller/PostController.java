package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.CommentCreateDTO;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.dto.PostCreateDTO;
import com.eleven.studyroom.dto.PostLikeDTO;
import com.eleven.studyroom.dto.PostListQuery;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.CommentService;
import com.eleven.studyroom.service.PostService;
import com.eleven.studyroom.util.VisitorIdResolver;
import com.eleven.studyroom.vo.CommentVO;
import com.eleven.studyroom.vo.PostLikeVO;
import com.eleven.studyroom.vo.PostVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 帖子接口（契约 C22 ~ C25，以及挂在帖子下的 C26 / C27 评论）。
 *
 * <p><b>鉴权口径：</b>GET 列表/详情/评论列表是公开接口（可带 token 派生 {@code liked}），
 * POST 发帖、PUT 点赞、POST 发评论需要登录。这个差异由
 * {@code SecurityPaths.PUBLIC_MATCHERS} 按 HTTP 方法区分，本类不需要额外注解。</p>
 *
 * <p><b>身份来源：</b>authorId / userId 一律取自 {@link UserContext}，DTO 里根本不声明这些字段，
 * 所以「前端伪造 authorId」这条路不存在。</p>
 */
@RestController
@RequestMapping("/api/posts")
public class PostController {

    @Autowired
    private PostService postService;
    @Autowired
    private CommentService commentService;

    /**
     * GET /api/posts —— 帖子列表。
     *
     * @param sort 仅 hot（默认，点赞+评论）/ createTime；其他值 400
     */
    @GetMapping
    public Result<PageResult<PostVO>> list(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long authorId,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize) {

        PostListQuery query = PostListQuery.from(title, categoryId, authorId,
                page, pageSize, sort, order);
        return Result.success(postService.page(query, UserContext.getUserIdOrNull()));
    }

    /**
     * POST /api/posts —— 发帖。
     *
     * <p>标题 &gt;100 字、配图 &gt;9 张、配图非 http(s) URL 都是 HTTP 400 + code=0。</p>
     */
    @PostMapping
    public Result<PostVO> create(@Valid @RequestBody PostCreateDTO dto) {
        return Result.success(postService.create(UserContext.getUserId(), dto));
    }

    /**
     * GET /api/posts/{id} —— 帖子详情，有效访问使阅读量 +1（当日首次）。
     *
     * <p>帖子不存在 / 已删除 → 200 + 3001。</p>
     */
    @GetMapping("/{id}")
    public Result<PostVO> detail(@PathVariable Long id, HttpServletRequest request) {
        return Result.success(postService.detail(id, UserContext.getUserIdOrNull(),
                VisitorIdResolver.resolve(request)));
    }

    /**
     * PUT /api/posts/{id}/like —— 设置点赞状态（真幂等）。
     *
     * <p>同一状态重复提交不会重复计数；响应返回服务端确认后的 liked 与最新 likeCount。</p>
     */
    @PutMapping("/{id}/like")
    public Result<PostLikeVO> like(@PathVariable Long id, @Valid @RequestBody PostLikeDTO dto) {
        return Result.success(postService.setLiked(UserContext.getUserId(), id, dto.getLiked()));
    }

    /**
     * GET /api/posts/{id}/comments —— 评论列表（公开）。
     *
     * <p>契约未定义「帖子不存在」的业务码，因此不校验父帖，直接按 postId 查
     * —— 不存在的帖子自然返回空列表，前端展示「暂无评论」即可。</p>
     */
    @GetMapping("/{id}/comments")
    public Result<PageResult<CommentVO>> comments(
            @PathVariable Long id,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize) {

        return Result.success(commentService.pageByPost(id,
                PageQuery.createTimeDesc(page, pageSize, sort, order)));
    }

    /**
     * POST /api/posts/{id}/comments —— 发表评论，同事务内 commentCount +1。
     *
     * <p>帖子不存在 → 200 + 3001。</p>
     */
    @PostMapping("/{id}/comments")
    public Result<CommentVO> addComment(@PathVariable Long id,
                                        @Valid @RequestBody CommentCreateDTO dto) {
        return Result.success(commentService.create(UserContext.getUserId(), id, dto));
    }
}
